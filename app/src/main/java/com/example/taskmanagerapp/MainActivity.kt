package com.example.taskmanagerapp

import android.app.Activity
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: TaskAdapter
    private lateinit var db: TaskDatabase
    private lateinit var emptyView: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var textProgress: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var chipGroupCategories: ChipGroup
    private lateinit var tvAppTitle: TextView
    private lateinit var btnFilterSort: ImageButton
    private lateinit var btnRecycleBin: ImageButton
    private lateinit var btnSync: ImageButton
    private lateinit var btnLogout: ImageButton
    private lateinit var fabAdd: FloatingActionButton

    private lateinit var firebaseService: FirebaseService

    private val categories = listOf("Personnel", "Travail", "Courses", "Santé", "Loisirs", "Autre")
    private val recurrenceOptions = listOf("Jamais", "Tous les jours", "Toutes les semaines", "Tous les mois")
    private var currentFilterCategory: String? = null // null = Tout

    private var currentSortBy = SortBy.CREATION_DATE
    private var currentViewMode = ViewMode.LIST
    private var isRecycleBinMode = false
    
    // **CORRECTION : Pour la mise à jour visuelle immédiate du fichier**
    private var tempAttachmentUris = mutableListOf<String>()
    private lateinit var attachmentsContainerRef: LinearLayout

    private fun createAttachmentView(uri: String): View {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 8, 0, 8)
        }
        val tv = TextView(this).apply {
            text = getFileName(Uri.parse(uri)) ?: "Fichier joint"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        
        val outValue = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)
        val selectableBackground = outValue.resourceId

        val btnView = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_view)
            setBackgroundResource(selectableBackground)
            setOnClickListener { openFile(uri) }
        }
        val btnRemove = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setBackgroundResource(selectableBackground)
            setOnClickListener { 
                tempAttachmentUris.remove(uri)
                attachmentsContainerRef.removeView(layout)
            }
        }
        layout.addView(tv)
        layout.addView(btnView)
        layout.addView(btnRemove)
        return layout
    }

    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val clipData = result.data?.clipData
            if (clipData != null) {
                for (i in 0 until clipData.itemCount) {
                    val uri = clipData.getItemAt(i).uri
                    addAttachmentUri(uri)
                }
            } else {
                result.data?.data?.let { uri ->
                    addAttachmentUri(uri)
                }
            }
        }
    }

    private fun addAttachmentUri(uri: Uri) {
        val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
        contentResolver.takePersistableUriPermission(uri, takeFlags)
        val uriString = uri.toString()
        tempAttachmentUris.add(uriString)
        if (::attachmentsContainerRef.isInitialized) {
            attachmentsContainerRef.addView(createAttachmentView(uriString))
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (!isGranted) {
            Toast.makeText(this, "Les notifications ne fonctionneront pas sans cette permission.", Toast.LENGTH_LONG).show()
        }
    }

    enum class SortBy { CREATION_DATE, DUE_DATE, PRIORITY }
    enum class ViewMode { LIST, GRID }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = TaskDatabase.getDatabase(this)
        firebaseService = FirebaseService()

        initViews()
        setupRecyclerView()
        setupListeners()
        askNotificationPermission()

        lifecycleScope.launch {
            val remoteTasks = firebaseService.getTasks()
            db.taskDao().insertAll(remoteTasks)
            loadTasks()
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.recyclerView)
        fabAdd = findViewById(R.id.fabAdd)
        val searchEditText = findViewById<TextInputEditText>(R.id.searchEditText)
        emptyView = findViewById(R.id.emptyView)
        textProgress = findViewById(R.id.textProgress)
        progressBar = findViewById(R.id.progressBar)
        chipGroupCategories = findViewById(R.id.chipGroupCategories)
        tvAppTitle = findViewById(R.id.tvAppTitle)
        btnFilterSort = findViewById(R.id.btnFilterSort)
        btnRecycleBin = findViewById(R.id.btnRecycleBin)
        btnSync = findViewById(R.id.btnSync)
        btnLogout = findViewById(R.id.btnLogout)

        searchEditText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchTasks(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupRecyclerView() {
        adapter = TaskAdapter(listOf(), ::onTaskChecked, ::onTaskClick, ::onAttachmentClick, ::onShareClick, isRecycleBinMode)
        updateLayoutManager()
        recyclerView.adapter = adapter
        setupSwipeToDelete()
    }

    private fun updateLayoutManager() {
        if (currentViewMode == ViewMode.LIST) {
            recyclerView.layoutManager = LinearLayoutManager(this)
        } else {
            recyclerView.layoutManager = GridLayoutManager(this, 2)
        }
    }

    private fun setupListeners() {
        fabAdd.setOnClickListener {
            if (isRecycleBinMode) {
                emptyRecycleBin()
            } else {
                showTaskDialog()
            }
        }

        chipGroupCategories.setOnCheckedStateChangeListener { group, checkedIds ->
            if (checkedIds.isEmpty()) {
                currentFilterCategory = null
            } else {
                val chip = group.findViewById<Chip>(checkedIds[0])
                val category = chip.text.toString()
                currentFilterCategory = if (category == "Tout") null else category
            }
            loadTasks()
        }

        btnFilterSort.setOnClickListener {
            showFilterSortDialog()
        }

        btnRecycleBin.setOnClickListener {
            toggleRecycleBinMode()
        }

        btnSync.setOnClickListener {
            lifecycleScope.launch {
                val remoteTasks = firebaseService.getTasks()
                db.taskDao().insertAll(remoteTasks)
                loadTasks()
                Toast.makeText(this@MainActivity, "Actualisation réussie", Toast.LENGTH_SHORT).show()
            }
        }

        btnLogout.setOnClickListener {
            lifecycleScope.launch {
                // Vérifier si l'utilisateur a des tâches dans Firestore
                val hasNoTasks = firebaseService.isUserTasksEmpty()

                if (hasNoTasks) {
                    // Pas de tâches → supprimer le compte (Firestore registry + Auth)
                    firebaseService.deleteUserAccount()
                    Toast.makeText(this@MainActivity, "Compte supprimé (aucune tâche)", Toast.LENGTH_SHORT).show()
                }

                // Vider la base locale
                db.taskDao().deleteAll()
                firebaseService.signOut()

                // Déconnexion de Google Client pour forcer le choix de compte
                val gso = com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
                    com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
                ).build()
                val googleSignInClient = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(this@MainActivity, gso)

                googleSignInClient.signOut().addOnCompleteListener {
                    val intent = Intent(this@MainActivity, LoginActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    finish()
                }
            }
        }
    }

    private fun toggleRecycleBinMode() {
        isRecycleBinMode = !isRecycleBinMode
        if (isRecycleBinMode) {
            tvAppTitle.text = "Corbeille"
            textProgress.visibility = View.GONE
            progressBar.visibility = View.GONE
            btnRecycleBin.setImageResource(android.R.drawable.ic_menu_revert)
            fabAdd.setImageResource(android.R.drawable.ic_menu_delete)
            fabAdd.backgroundTintList = getColorStateList(android.R.color.holo_red_dark)
            chipGroupCategories.visibility = View.GONE
            btnFilterSort.visibility = View.GONE
            btnSync.visibility = View.GONE
            btnLogout.visibility = View.GONE
        } else {
            tvAppTitle.text = "Mes Tâches"
            textProgress.visibility = View.VISIBLE
            progressBar.visibility = View.VISIBLE
            btnRecycleBin.setImageResource(android.R.drawable.ic_menu_delete)
            fabAdd.setImageResource(android.R.drawable.ic_input_add)
            fabAdd.backgroundTintList = getColorStateList(R.color.purple_500)
            chipGroupCategories.visibility = View.VISIBLE
            btnFilterSort.visibility = View.VISIBLE
            btnSync.visibility = View.VISIBLE
            btnLogout.visibility = View.VISIBLE
        }
        loadTasks()
    }

    private fun setupSwipeToDelete() {
        val swipeHandler = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean = false
            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                val task = adapter.getTaskAt(position)
                if (isRecycleBinMode) {
                    permanentlyDeleteTask(task)
                } else {
                    moveToRecycleBin(task)
                }
            }
        }
        ItemTouchHelper(swipeHandler).attachToRecyclerView(recyclerView)
    }

    private fun loadTasks() {
        lifecycleScope.launch {
            val tasks = if (isRecycleBinMode) db.taskDao().getDeletedTasks() else db.taskDao().getAllTasks()
            var filteredTasks = if (currentFilterCategory == null || isRecycleBinMode) tasks else tasks.filter { it.category == currentFilterCategory }
            if (!isRecycleBinMode) {
                filteredTasks = when (currentSortBy) {
                    SortBy.CREATION_DATE -> filteredTasks.sortedByDescending { it.creationDate }
                    SortBy.DUE_DATE -> filteredTasks.sortedBy { if (it.dueDate == 0L) Long.MAX_VALUE else it.dueDate }
                    SortBy.PRIORITY -> filteredTasks.sortedWith(compareByDescending<Task> { it.priority }.thenBy { it.dueDate })
                }
            }
            updateList(filteredTasks)
            if (!isRecycleBinMode) updateStatistics(tasks) else {
                textProgress.text = "${filteredTasks.size} éléments dans la corbeille"
                progressBar.progress = 0
            }
        }
    }

    private fun searchTasks(query: String) {
        lifecycleScope.launch {
            val tasks = if (query.isEmpty()) {
                if (isRecycleBinMode) db.taskDao().getDeletedTasks() else db.taskDao().getAllTasks()
            } else {
                db.taskDao().searchTasks(query)
            }
            val filteredTasks = if (currentFilterCategory == null) tasks else tasks.filter { it.category == currentFilterCategory }
            updateList(filteredTasks)
        }
    }

    private fun updateStatistics(tasks: List<Task>) {
        val total = tasks.size
        val done = tasks.count { it.isDone }
        val progress = if (total > 0) (done * 100) / total else 0
        textProgress.text = "$done terminées sur $total"
        progressBar.progress = progress
    }

    private fun updateList(tasks: List<Task>) {
        if (tasks.isEmpty()) {
            recyclerView.visibility = View.GONE
            emptyView.visibility = View.VISIBLE
            emptyView.text = if (isRecycleBinMode) "Corbeille vide" else "Aucune tâche trouvée"
        } else {
            recyclerView.visibility = View.VISIBLE
            emptyView.visibility = View.GONE
            adapter = TaskAdapter(tasks, ::onTaskChecked, ::onTaskClick, ::onAttachmentClick, ::onShareClick, isRecycleBinMode)
            recyclerView.adapter = adapter
        }
    }

    private fun showFilterSortDialog() {
        val builder = AlertDialog.Builder(this)
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_filter_sort, null)
        val radioGroupSort = view.findViewById<RadioGroup>(R.id.radioGroupSort)
        val radioGroupView = view.findViewById<RadioGroup>(R.id.radioGroupView)
        when (currentSortBy) {
            SortBy.CREATION_DATE -> radioGroupSort.check(R.id.sortDateCreated)
            SortBy.DUE_DATE -> radioGroupSort.check(R.id.sortDueDate)
            SortBy.PRIORITY -> radioGroupSort.check(R.id.sortPriority)
        }
        when (currentViewMode) {
            ViewMode.LIST -> radioGroupView.check(R.id.viewList)
            ViewMode.GRID -> radioGroupView.check(R.id.viewGrid)
        }
        builder.setView(view)
        builder.setTitle("Filtres et Affichage")
        builder.setPositiveButton("Appliquer") { _, _ ->
            currentSortBy = when (radioGroupSort.checkedRadioButtonId) {
                R.id.sortDueDate -> SortBy.DUE_DATE
                R.id.sortPriority -> SortBy.PRIORITY
                else -> SortBy.CREATION_DATE
            }
            val newViewMode = when (radioGroupView.checkedRadioButtonId) {
                R.id.viewGrid -> ViewMode.GRID
                else -> ViewMode.LIST
            }
            if (newViewMode != currentViewMode) {
                currentViewMode = newViewMode
                updateLayoutManager()
            }
            loadTasks()
        }
        builder.setNegativeButton("Annuler", null)
        builder.show()
    }

    private fun showTaskDialog(task: Task? = null) {
        val builder = AlertDialog.Builder(this)
        builder.setTitle(if (task == null) "Nouvelle tâche" else "Modifier la tâche")
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_task, null)
        
        val editTitle = view.findViewById<TextInputEditText>(R.id.editTitle)
        val editDescription = view.findViewById<TextInputEditText>(R.id.editDescription)
        val spinnerCategory = view.findViewById<Spinner>(R.id.spinnerCategory)
        val spinnerRecurrence = view.findViewById<Spinner>(R.id.spinnerRecurrence)
        val radioGroup = view.findViewById<RadioGroup>(R.id.radioGroupPriority)
        val btnDate = view.findViewById<Button>(R.id.btnDate)
        val btnAddSubTask = view.findViewById<Button>(R.id.btnAddSubTask)
        val subTasksContainer = view.findViewById<LinearLayout>(R.id.subTasksContainer)
        val recurrenceLayout = view.findViewById<LinearLayout>(R.id.recurrenceLayout)
        val btnAttachment = view.findViewById<Button>(R.id.btnAttachment)
        attachmentsContainerRef = view.findViewById<LinearLayout>(R.id.attachmentsContainer)
        val textDate = view.findViewById<TextView>(R.id.textDate)
        val btnRemoveDate = view.findViewById<ImageButton>(R.id.btnRemoveDate)

        val categoryAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, categories)
        categoryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerCategory.adapter = categoryAdapter

        val recurrenceAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, recurrenceOptions)
        recurrenceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerRecurrence.adapter = recurrenceAdapter

        val subTasks = mutableListOf<SubTask>()
        if (!task?.subTasksJson.isNullOrEmpty()) {
            subTasks.addAll(Gson().fromJson<List<SubTask>>(task!!.subTasksJson, object : TypeToken<List<SubTask>>() {}.type))
        }

        fun addSubTaskView(subTaskTitle: String, isDone: Boolean) {
            val subTaskView = LayoutInflater.from(this).inflate(R.layout.sub_task_item, subTasksContainer, false)
            val subTaskEditText = subTaskView.findViewById<EditText>(R.id.subTaskEditText)
            val subTaskCheckBox = subTaskView.findViewById<CheckBox>(R.id.subTaskCheckBox)
            val btnRemoveSubTask = subTaskView.findViewById<ImageButton>(R.id.btnRemoveSubTask)
            
            subTaskEditText.setText(subTaskTitle)
            subTaskCheckBox.isChecked = isDone
            
            btnRemoveSubTask.setOnClickListener { 
                subTasksContainer.removeView(subTaskView)
            }
            subTasksContainer.addView(subTaskView)
        }

        subTasksContainer.removeAllViews()
        for (subTask in subTasks) {
            addSubTaskView(subTask.title, subTask.isDone)
        }

        btnAddSubTask.setOnClickListener {
            addSubTaskView("", false)
        }

        var selectedDate = task?.dueDate ?: 0L
        tempAttachmentUris.clear()
        task?.attachmentPath?.let { path ->
            tempAttachmentUris.addAll(parseAttachments(path))
        }
        
        fun updateDateDisplay() {
            if (selectedDate > 0L) {
                val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                textDate.text = "Date limite: " + sdf.format(Date(selectedDate))
                btnRemoveDate.visibility = View.VISIBLE
                recurrenceLayout.visibility = View.VISIBLE
            } else {
                textDate.text = "Aucune date sélectionnée"
                btnRemoveDate.visibility = View.GONE
                recurrenceLayout.visibility = View.GONE
            }
        }
        
        fun updateAttachmentDisplay() {
            attachmentsContainerRef.removeAllViews()
            for (uriString in tempAttachmentUris) {
                attachmentsContainerRef.addView(createAttachmentView(uriString))
            }
        }

        task?.let {
            editTitle.setText(it.title)
            editDescription.setText(it.description)
            when(it.priority) {
                0 -> radioGroup.check(R.id.radioLow)
                1 -> radioGroup.check(R.id.radioMedium)
                2 -> radioGroup.check(R.id.radioHigh)
            }
            val categoryIndex = categories.indexOf(it.category)
            if (categoryIndex >= 0) spinnerCategory.setSelection(categoryIndex)
            
            val recurrenceIndex = recurrenceOptions.indexOf(it.recurrenceRule ?: "Jamais")
            if (recurrenceIndex >= 0) spinnerRecurrence.setSelection(recurrenceIndex)

            updateDateDisplay()
            updateAttachmentDisplay()
        } ?: run {
             recurrenceLayout.visibility = View.GONE
             btnRemoveDate.visibility = View.GONE
             updateAttachmentDisplay()
        }

        btnDate.setOnClickListener {
            val calendar = Calendar.getInstance()
            if (selectedDate > 0L) calendar.timeInMillis = selectedDate
            DatePickerDialog(this, { _, year, month, dayOfMonth ->
                val tempCalendar = Calendar.getInstance()
                tempCalendar.set(year, month, dayOfMonth)
                TimePickerDialog(this, { _, hourOfDay, minute ->
                    tempCalendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                    tempCalendar.set(Calendar.MINUTE, minute)
                    tempCalendar.set(Calendar.SECOND, 0)
                    selectedDate = tempCalendar.timeInMillis
                    updateDateDisplay()
                }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show()
            }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
        }

        btnRemoveDate.setOnClickListener { selectedDate = 0L; updateDateDisplay() }
        
        btnAttachment.setOnClickListener { openFilePicker() }

        builder.setView(view)
        builder.setPositiveButton("Enregistrer", null)
        builder.setNegativeButton("Annuler", null)
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = editTitle.text.toString().trim()
                val description = editDescription.text.toString().trim()
                val category = spinnerCategory.selectedItem?.toString()?.trim() ?: ""
                var recurrenceRule: String? = spinnerRecurrence.selectedItem?.toString()
                if (selectedDate == 0L) recurrenceRule = "Jamais"
                
                val priorityRadioId = radioGroup.checkedRadioButtonId
                
                if (title.isEmpty() || description.isEmpty() || category.isEmpty() || priorityRadioId == -1) {
                    Toast.makeText(this@MainActivity, "Veuillez remplir les champs obligatoires (Titre, Description, Catégorie, Priorité).", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val priority = when(priorityRadioId) {
                    R.id.radioHigh -> 2
                    R.id.radioLow -> 0
                    else -> 1
                }
                
                val currentSubTasks = (0 until subTasksContainer.childCount).map {
                    val subTaskView = subTasksContainer.getChildAt(it)
                    val subTaskEditText = subTaskView.findViewById<EditText>(R.id.subTaskEditText)
                    val subTaskCheckBox = subTaskView.findViewById<CheckBox>(R.id.subTaskCheckBox)
                    SubTask(subTaskEditText.text.toString(), subTaskCheckBox.isChecked)
                }
                val subTasksJson = Gson().toJson(currentSubTasks)
                
                val isTaskDone = if (currentSubTasks.isNotEmpty()) {
                    currentSubTasks.all { it.isDone }
                } else {
                    task?.isDone ?: false
                }

                val finalAttachmentsJson = if (tempAttachmentUris.isNotEmpty()) Gson().toJson(tempAttachmentUris) else null

                if (task == null) {
                    addTask(title, description, priority, selectedDate, category, finalAttachmentsJson, subTasksJson, recurrenceRule, isTaskDone)
                } else {
                    updateTask(task.copy(title = title, description = description, priority = priority, dueDate = selectedDate, category = category, attachmentPath = finalAttachmentsJson, subTasksJson = subTasksJson, recurrenceRule = recurrenceRule, isDone = isTaskDone))
                }
                dialog.dismiss()
            }
        }
        dialog.show()
    }
    
    private fun openFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        filePickerLauncher.launch(intent)
    }

    private fun openFile(uriString: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString))
            intent.flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Impossible d'ouvrir le fichier", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun getFileName(uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            contentResolver.query(uri, null, null, null, null)?.use {
                if (it.moveToFirst()) {
                    val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) result = it.getString(index)
                }
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/')
            if (cut != null && cut != -1) result = result?.substring(cut + 1)
        }
        return result
    }

    private fun parseAttachments(path: String?): List<String> {
        if (path.isNullOrEmpty()) return emptyList()
        return try {
            Gson().fromJson<List<String>>(path, object : TypeToken<List<String>>() {}.type) ?: listOf(path)
        } catch (e: Exception) {
            listOf(path)
        }
    }

    private fun addTask(title: String, description: String, priority: Int, dueDate: Long, category: String, attachment: String?, subTasksJson: String?, recurrenceRule: String?, isDone: Boolean = false) {
        lifecycleScope.launch {
            val uris = parseAttachments(attachment)
            val finalUris = mutableListOf<String>()
            
            for (uriString in uris) {
                if (uriString.startsWith("content://")) {
                    val fileUri = Uri.parse(uriString)
                    val uploadedUrl = firebaseService.uploadFile(fileUri)
                    if (uploadedUrl != null) {
                        finalUris.add(uploadedUrl)
                    } else {
                        finalUris.add(uriString)
                    }
                } else {
                    finalUris.add(uriString)
                }
            }

            val finalAttachmentsJson = if (finalUris.isNotEmpty()) Gson().toJson(finalUris) else null

            val task = Task(
                title = title, 
                description = description, 
                priority = priority, 
                dueDate = dueDate, 
                category = category, 
                attachmentPath = finalAttachmentsJson, 
                subTasksJson = subTasksJson, 
                recurrenceRule = recurrenceRule,
                isDone = isDone
            )
            val taskId = db.taskDao().insert(task)
            val newTask = task.copy(id = taskId.toInt())
            firebaseService.syncTask(newTask)
            
            if (newTask.dueDate > 0) {
                scheduleNotification(newTask)
            }
            loadTasks()
        }
    }

    private fun updateTask(task: Task) {
        lifecycleScope.launch {
            val uris = parseAttachments(task.attachmentPath)
            val finalUris = mutableListOf<String>()
            
            for (uriString in uris) {
                if (uriString.startsWith("content://")) {
                    val fileUri = Uri.parse(uriString)
                    val uploadedUrl = firebaseService.uploadFile(fileUri)
                    if (uploadedUrl != null) {
                        finalUris.add(uploadedUrl)
                    } else {
                        finalUris.add(uriString)
                    }
                } else {
                    finalUris.add(uriString)
                }
            }

            val finalAttachmentsJson = if (finalUris.isNotEmpty()) Gson().toJson(finalUris) else null
            
            val updatedTask = task.copy(attachmentPath = finalAttachmentsJson)
            db.taskDao().update(updatedTask)
            firebaseService.syncTask(updatedTask)
            
            if (updatedTask.dueDate > 0 && !updatedTask.isDone) {
                scheduleNotification(updatedTask)
            } else {
                cancelNotification(updatedTask)
            }
            loadTasks()
        }
    }

    private fun onTaskChecked(task: Task) {
        lifecycleScope.launch {
            db.taskDao().update(task)
            firebaseService.syncTask(task)
            if (task.isDone) {
                cancelNotification(task)
            } else if(task.dueDate > 0) {
                scheduleNotification(task)
            }
            loadTasks()
        }
    }
    
    private fun onTaskClick(task: Task) {
        if (isRecycleBinMode) {
             AlertDialog.Builder(this).setTitle("Restaurer ?").setMessage("Voulez-vous restaurer cette tâche ?").setPositiveButton("Oui") { _, _ -> restoreTask(task) }.setNegativeButton("Non", null).show()
        } else {
            showTaskDialog(task)
        }
    }

    private fun onAttachmentClick(task: Task) {
        task.attachmentPath?.let { path ->
            val uris = parseAttachments(path)
            if (uris.size == 1) {
                openFile(uris[0])
            } else if (uris.isNotEmpty()) {
                val fileNames = uris.map { getFileName(Uri.parse(it)) ?: "Fichier" }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("Ouvrir un fichier")
                    .setItems(fileNames) { _, which ->
                        openFile(uris[which])
                    }
                    .show()
            }
        }
    }

    private fun onShareClick(task: Task) {
        val shareText = buildString {
            append("Tâche : ${task.title}\n")
            if (task.description.isNotEmpty()) append("\nDescription : ${task.description}\n")
            if (task.dueDate > 0) append("\nDate limite : ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(task.dueDate))}\n")
        }
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
        }
        startActivity(Intent.createChooser(sendIntent, "Partager la tâche via"))
    }

    private fun moveToRecycleBin(task: Task) {
        lifecycleScope.launch {
            val updatedTask = task.copy(isDeleted = true, deletionDate = System.currentTimeMillis())
            db.taskDao().update(updatedTask)
            firebaseService.syncTask(updatedTask)
            cancelNotification(updatedTask)
            loadTasks()
            Snackbar.make(recyclerView, "Tâche déplacée dans la corbeille", Snackbar.LENGTH_LONG).setAction("Annuler") { restoreTask(updatedTask) }.show()
        }
    }
    
    private fun restoreTask(task: Task) {
        lifecycleScope.launch {
            val restoredTask = task.copy(isDeleted = false, deletionDate = 0L)
            db.taskDao().update(restoredTask)
            firebaseService.syncTask(restoredTask)
            if (restoredTask.dueDate > 0) {
                scheduleNotification(restoredTask)
            }
            loadTasks()
        }
    }
    
    private fun permanentlyDeleteTask(task: Task) {
        lifecycleScope.launch {
            db.taskDao().delete(task)
            firebaseService.deleteTask(task)
            cancelNotification(task)
            loadTasks()
        }
    }
    
    private fun emptyRecycleBin() {
        AlertDialog.Builder(this).setTitle("Vider la corbeille").setMessage("Toutes les tâches dans la corbeille seront supprimées définitivement.").setPositiveButton("Vider") { _, _ ->
                 lifecycleScope.launch {
                     val deleted = db.taskDao().getDeletedTasks()
                     deleted.forEach { 
                         db.taskDao().delete(it) 
                         firebaseService.deleteTask(it)
                         cancelNotification(it)
                     }
                     loadTasks()
                     Toast.makeText(this@MainActivity, "Corbeille vidée", Toast.LENGTH_SHORT).show()
                 }
            }.setNegativeButton("Annuler", null).show()
    }

    private fun scheduleNotification(task: Task) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            showExactAlarmPermissionDialog()
            return
        }

        val intent = Intent(this, ReminderReceiver::class.java).apply {
            putExtra("taskId", task.id)
            putExtra("taskTitle", task.title)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            task.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerTime = task.dueDate
        if (triggerTime > System.currentTimeMillis()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
        }
    }
    
    private fun showExactAlarmPermissionDialog() {
        AlertDialog.Builder(this)
            .setTitle("Permission requise")
            .setMessage("Pour garantir que les rappels fonctionnent correctement, l'application a besoin de la permission de programmer des alarmes exactes. Veuillez l'activer dans les paramètres.")
            .setPositiveButton("Paramètres") { _, _ ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun cancelNotification(task: Task) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            task.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }
}