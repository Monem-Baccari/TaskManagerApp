package com.example.taskmanagerapp

import android.net.Uri
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

class FirebaseService {

    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()
    private val gson = Gson()

    // Collection Firestore de registre : stocke le mapping UID -> userXTasks
    private val registryCollection = "userRegistry"

    // Cache locale du nom de collection pour l'utilisateur courant
    private var cachedCollectionName: String? = null

    /**
     * Retourne la collection de premier niveau correspondant à l'utilisateur connecté.
     * Utilise un registre Firestore (userRegistry) pour attribuer automatiquement
     * user1Tasks, user2Tasks, user3Tasks, etc. à chaque nouveau compte.
     */
    suspend fun getUserCollection(): String {
        val uid = auth.currentUser?.uid ?: return "unknownUserTasks"

        // Retourner la valeur en cache si elle existe
        cachedCollectionName?.let { return it }

        try {
            // 1. Vérifier si cet UID a déjà une collection attribuée
            val docSnapshot = db.collection(registryCollection).document(uid).get().await()
            if (docSnapshot.exists()) {
                val collectionName = docSnapshot.getString("collectionName") ?: "unknownUserTasks"
                cachedCollectionName = collectionName
                return collectionName
            }

            // 2. Sinon, attribuer le prochain numéro disponible
            val allRegistries = db.collection(registryCollection).get().await()
            val existingNumbers = allRegistries.documents.mapNotNull { doc ->
                val name = doc.getString("collectionName") ?: return@mapNotNull null
                // Extraire le numéro de "userXTasks"
                val regex = Regex("user(\\d+)Tasks")
                regex.find(name)?.groupValues?.get(1)?.toIntOrNull()
            }

            val nextNumber = if (existingNumbers.isEmpty()) 1 else (existingNumbers.max() + 1)
            val newCollectionName = "user${nextNumber}Tasks"

            // 3. Enregistrer dans le registre
            val registryData = mapOf(
                "collectionName" to newCollectionName,
                "email" to (auth.currentUser?.email ?: ""),
                "createdAt" to Timestamp.now()
            )
            db.collection(registryCollection).document(uid).set(registryData).await()

            cachedCollectionName = newCollectionName
            return newCollectionName

        } catch (e: Exception) {
            e.printStackTrace()
            return "Tasks_${uid}"
        }
    }

    fun isUserSignedIn(): Boolean {
        return auth.currentUser != null
    }

    suspend fun signInWithGoogle(idToken: String): Boolean {
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            auth.signInWithCredential(credential).await()
            // Réinitialiser le cache après connexion
            cachedCollectionName = null
            // Initialiser la collection pour ce nouvel utilisateur
            getUserCollection()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun signOut() {
        cachedCollectionName = null
        auth.signOut()
    }

    /**
     * Vérifie si l'utilisateur actuel a des tâches dans Firestore.
     * @return true si la collection de tâches est vide (aucune tâche)
     */
    suspend fun isUserTasksEmpty(): Boolean {
        if (auth.currentUser == null) return true
        return try {
            val collectionName = getUserCollection()
            val snapshot = db.collection(collectionName).limit(1).get().await()
            snapshot.isEmpty
        } catch (e: Exception) {
            e.printStackTrace()
            true
        }
    }

    /**
     * Supprime le compte de l'utilisateur actuel :
     * - Supprime l'entrée du registre (userRegistry)
     * - Supprime tous les documents de sa collection de tâches (si il en reste)
     * - Supprime le compte Firebase Auth
     */
    suspend fun deleteUserAccount(): Boolean {
        val user = auth.currentUser ?: return false
        val uid = user.uid

        return try {
            val collectionName = getUserCollection()

            // 1. Supprimer tous les documents de la collection de tâches
            val taskDocs = db.collection(collectionName).get().await()
            if (!taskDocs.isEmpty) {
                val batch = db.batch()
                taskDocs.documents.forEach { doc ->
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }

            // 2. Supprimer l'entrée du registre
            db.collection(registryCollection).document(uid).delete().await()

            // 3. Supprimer le compte Firebase Auth
            user.delete().await()

            cachedCollectionName = null
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun uploadFile(uri: Uri): String? {
        val userId = auth.currentUser?.uid ?: return null
        val fileName = UUID.randomUUID().toString()
        val fileRef = storage.reference.child("Files_$userId/$fileName")
        
        return try {
            fileRef.putFile(uri).await()
            fileRef.downloadUrl.await().toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun taskToFirestoreMap(task: Task): Map<String, Any?> {
        val subTasks: List<Map<String, Any>> = if (!task.subTasksJson.isNullOrEmpty()) {
            val type = object : TypeToken<List<SubTask>>() {}.type
            val subTaskList: List<SubTask> = gson.fromJson(task.subTasksJson, type)
            subTaskList.map { mapOf("titre" to it.title, "terminee" to it.isDone) }
        } else {
            emptyList()
        }

        return mapOf(
            "titre" to task.title,
            "description" to task.description,
            "terminee" to task.isDone,
            "priorite" to task.priority,
            "dateEcheance" to if (task.dueDate > 0) Timestamp(Date(task.dueDate)) else null,
            "categorie" to task.category,
            "dateCreation" to Timestamp(Date(task.creationDate)),
            "sousTaches" to subTasks,
            "attachmentPath" to task.attachmentPath,
            "isDeleted" to task.isDeleted,
            "recurrenceRule" to task.recurrenceRule
        )
    }

    suspend fun syncTask(task: Task) {
        if (auth.currentUser == null) return
        try {
            val taskMap = taskToFirestoreMap(task)
            db.collection(getUserCollection())
                .document(task.id.toString())
                .set(taskMap, SetOptions.merge())
                .await()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun syncAllTasks(tasks: List<Task>) {
        if (auth.currentUser == null) return
        try {
            val batch = db.batch()
            val collectionName = getUserCollection()
            tasks.forEach { task ->
                val docRef = db.collection(collectionName).document(task.id.toString())
                val taskMap = taskToFirestoreMap(task)
                batch.set(docRef, taskMap)
            }
            batch.commit().await()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun getTasks(): List<Task> {
        if (auth.currentUser == null) return emptyList()
        return try {
            val snapshot = db.collection(getUserCollection()).get().await()
            snapshot.documents.mapNotNull { doc ->
                val subTasksList = (doc.get("sousTaches") as? List<Map<String, Any>>)?.map {
                    SubTask(it["titre"] as? String ?: "", it["terminee"] as? Boolean ?: false)
                } ?: emptyList()

                Task(
                    id = doc.id.toIntOrNull() ?: 0,
                    title = doc.getString("titre") ?: "",
                    description = doc.getString("description") ?: "",
                    isDone = doc.getBoolean("terminee") ?: false,
                    priority = (doc.getLong("priorite") ?: 1L).toInt(),
                    dueDate = doc.getTimestamp("dateEcheance")?.toDate()?.time ?: 0L,
                    category = doc.getString("categorie") ?: "Personnel",
                    creationDate = doc.getTimestamp("dateCreation")?.toDate()?.time ?: System.currentTimeMillis(),
                    subTasksJson = gson.toJson(subTasksList),
                    attachmentPath = doc.getString("attachmentPath"),
                    isDeleted = doc.getBoolean("isDeleted") ?: false,
                    recurrenceRule = doc.getString("recurrenceRule")
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun deleteTask(task: Task) {
        if (auth.currentUser == null) return
        try {
            db.collection(getUserCollection())
                .document(task.id.toString())
                .delete()
                .await()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}