package com.kb76.workouttrackerpro

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatCheckBox

class BodyPartSelectorDialog(
    context: Context,
    private val availableBodyParts: List<String>, // Now passed in from database
    private val preSelected: List<String> = emptyList(),
    private val onComplete: (List<String>) -> Unit
) : Dialog(context) {

    private val selectedBodyParts = mutableSetOf<String>()
    private val checkboxes = mutableListOf<AppCompatCheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTitle("Select Body Parts")

        selectedBodyParts.addAll(preSelected)

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 40)
        }

        availableBodyParts.forEach { bodyPart ->
            val checkbox = AppCompatCheckBox(context).apply {
                text = bodyPart
                textSize = 18f
                isChecked = preSelected.contains(bodyPart)
                setPadding(20, 20, 20, 20)
                setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked) {
                        selectedBodyParts.add(bodyPart)
                    } else {
                        selectedBodyParts.remove(bodyPart)
                    }
                }
            }
            checkboxes.add(checkbox)
            layout.addView(checkbox)
        }

        val doneButton = Button(context).apply {
            text = "Done"
            setOnClickListener {
                onComplete(selectedBodyParts.toList())
                dismiss()
            }
        }

        layout.addView(doneButton)
        setContentView(layout)
    }
}