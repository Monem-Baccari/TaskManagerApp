package com.example.taskmanagerapp

import android.graphics.Color
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class TaskAdapter(
    private var tasks: List<Task>,
    private val onTaskChecked: (Task) -> Unit,
    private val onTaskClick: (Task) -> Unit,
    private val onAttachmentClick: (Task) -> Unit,
    private val onShareClick: (Task) -> Unit,
    private val isRecycleBin: Boolean = false
) : RecyclerView.Adapter<TaskAdapter.TaskViewHolder>() {

    private val colorMap = mutableMapOf<Int, Int>()

    class TaskViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.taskTitle)
        val date: TextView = view.findViewById(R.id.taskDate)
        val category: TextView = view.findViewById(R.id.taskCategory)
        val done: CheckBox = view.findViewById(R.id.taskDone)
        val priority: View = view.findViewById(R.id.priorityIndicator)
        val attachment: ImageView = view.findViewById(R.id.imgAttachment)
        val subTaskProgressContainer: LinearLayout = view.findViewById(R.id.subTaskProgressContainer)
        val subTaskProgressText: TextView = view.findViewById(R.id.subTaskProgressText)
        val subTaskProgressBar: ProgressBar = view.findViewById(R.id.subTaskProgressBar)
        val btnShare: ImageButton = view.findViewById(R.id.btnShareTask)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_task, parent, false)
        return TaskViewHolder(view)
    }

    override fun getItemCount() = tasks.size

    fun getTaskAt(position: Int): Task {
        return tasks[position]
    }

    override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
        val task = tasks[position]
        holder.title.text = task.title
        holder.category.text = task.category
        
        if (!colorMap.containsKey(task.id)) {
            colorMap[task.id] = getRandomColor()
        }
        val titleColor = colorMap[task.id] ?: (holder.title.currentTextColor)
        holder.title.setTextColor(titleColor)

        if (task.isDone && !isRecycleBin) {
            holder.title.paintFlags = holder.title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            holder.title.alpha = 0.5f
        } else {
            holder.title.paintFlags = holder.title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            holder.title.alpha = 1.0f
        }

        if (task.dueDate > 0) {
            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            holder.date.text = sdf.format(Date(task.dueDate))
            holder.date.visibility = View.VISIBLE
        } else {
            holder.date.visibility = View.GONE
        }

        if (!task.attachmentPath.isNullOrEmpty() && task.attachmentPath != "[]") {
            holder.attachment.visibility = View.VISIBLE
            holder.attachment.setOnClickListener { onAttachmentClick(task) }
        } else {
            holder.attachment.visibility = View.GONE
            holder.attachment.setOnClickListener(null)
        }

        if (!task.subTasksJson.isNullOrEmpty()) {
            val subTasks = Gson().fromJson<List<SubTask>>(task.subTasksJson, object : TypeToken<List<SubTask>>() {}.type)
            if (subTasks.isNotEmpty()) {
                val completedSubTasks = subTasks.count { it.isDone }
                holder.subTaskProgressContainer.visibility = View.VISIBLE
                holder.subTaskProgressText.text = "$completedSubTasks/${subTasks.size}"
                holder.subTaskProgressBar.max = subTasks.size
                holder.subTaskProgressBar.progress = completedSubTasks
            } else {
                holder.subTaskProgressContainer.visibility = View.GONE
            }
        } else {
            holder.subTaskProgressContainer.visibility = View.GONE
        }

        val priorityColor = when (task.priority) {
            2 -> Color.RED
            1 -> Color.parseColor("#FFA500")
            else -> Color.parseColor("#4CAF50")
        }
        holder.priority.setBackgroundColor(priorityColor)

        if (isRecycleBin) {
            holder.done.visibility = View.GONE
            holder.btnShare.visibility = View.GONE
        } else {
            holder.done.visibility = View.VISIBLE
            holder.done.isEnabled = true
            holder.btnShare.visibility = View.VISIBLE
            holder.btnShare.setOnClickListener { onShareClick(task) }
        }

        holder.done.setOnCheckedChangeListener(null)
        holder.done.isChecked = task.isDone

        holder.done.setOnCheckedChangeListener { _, isChecked ->
            if (!isRecycleBin) {
                val updatedTask = task.copy(isDone = isChecked)
                onTaskChecked(updatedTask)
            }
        }

        holder.itemView.setOnClickListener { onTaskClick(task) }
        holder.itemView.setOnLongClickListener(null)
    }

    fun updateTasks(newTasks: List<Task>) {
        tasks = newTasks
        notifyDataSetChanged()
    }
    
    private fun getRandomColor(): Int {
        val rnd = Random
        return Color.argb(255, rnd.nextInt(200), rnd.nextInt(200), rnd.nextInt(200))
    }
}