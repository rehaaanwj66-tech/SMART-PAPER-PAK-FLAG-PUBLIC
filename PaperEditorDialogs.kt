package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.ExamPaper
import com.example.model.McqQuestion
import com.example.model.SubjectiveQuestion

@Composable
fun EditPaperHeaderDialog(
    paper: ExamPaper,
    onDismiss: () -> Unit,
    onSave: (ExamPaper) -> Unit
) {
    var title by remember(paper) { mutableStateOf(paper.examTitle) }
    var classGrade by remember(paper) { mutableStateOf(paper.classGrade) }
    var subject by remember(paper) { mutableStateOf(paper.subject) }
    var date by remember(paper) { mutableStateOf(paper.date) }
    var timeAllowed by remember(paper) { mutableStateOf(paper.timeAllowed) }
    var totalMarks by remember(paper) { mutableStateOf(paper.totalMarks.toString()) }
    var instructions by remember(paper) { mutableStateOf(paper.generalInstructions) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Exam Header & Instructions", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Exam Title") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = classGrade, onValueChange = { classGrade = it }, label = { Text("Class") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = timeAllowed, onValueChange = { timeAllowed = it }, label = { Text("Time") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = totalMarks,
                    onValueChange = { totalMarks = it.filter { c -> c.isDigit() } },
                    label = { Text("Total Marks") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("General Instructions") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    paper.copy(
                        examTitle = title,
                        classGrade = classGrade,
                        subject = subject,
                        date = date,
                        timeAllowed = timeAllowed,
                        totalMarks = totalMarks.toIntOrNull() ?: paper.totalMarks,
                        generalInstructions = instructions
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun EditSectionMetaDialog(
    heading: String,
    instruction: String,
    attemptCount: Int?,
    onDismiss: () -> Unit,
    onSave: (String, String, Int?) -> Unit
) {
    var h by remember(heading) { mutableStateOf(heading) }
    var inst by remember(instruction) { mutableStateOf(instruction) }
    var attempt by remember(attemptCount) { mutableStateOf(attemptCount?.toString().orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Section Heading", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = h, onValueChange = { h = it }, label = { Text("Section Heading") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = inst, onValueChange = { inst = it }, label = { Text("Section Instruction") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (attemptCount != null) {
                    OutlinedTextField(
                        value = attempt,
                        onValueChange = { attempt = it.filter { c -> c.isDigit() } },
                        label = { Text("Attempt Any (X)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(h, inst, attempt.toIntOrNull()) }) { Text("Save") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun EditMcqDialog(
    mcq: McqQuestion,
    onDismiss: () -> Unit,
    onSave: (McqQuestion) -> Unit
) {
    var prompt by remember(mcq) { mutableStateOf(mcq.prompt) }
    var optA by remember(mcq) { mutableStateOf(mcq.options.getOrElse(0) { "" }) }
    var optB by remember(mcq) { mutableStateOf(mcq.options.getOrElse(1) { "" }) }
    var optC by remember(mcq) { mutableStateOf(mcq.options.getOrElse(2) { "" }) }
    var optD by remember(mcq) { mutableStateOf(mcq.options.getOrElse(3) { "" }) }
    var correctIdx by remember(mcq) { mutableIntStateOf(mcq.correctIndex.coerceIn(0, 3)) }
    var marks by remember(mcq) { mutableStateOf(mcq.marks.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit MCQ", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Question") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                listOf(
                    0 to Pair("Option A", optA to { v: String -> optA = v }),
                    1 to Pair("Option B", optB to { v: String -> optB = v }),
                    2 to Pair("Option C", optC to { v: String -> optC = v }),
                    3 to Pair("Option D", optD to { v: String -> optD = v })
                ).forEach { (idx, data) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = correctIdx == idx, onClick = { correctIdx = idx })
                        Spacer(Modifier.width(4.dp))
                        OutlinedTextField(
                            value = data.second.first,
                            onValueChange = data.second.second,
                            label = { Text(data.first) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = marks,
                    onValueChange = { marks = it.filter { c -> c.isDigit() } },
                    label = { Text("Marks") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    mcq.copy(
                        prompt = prompt,
                        options = listOf(optA, optB, optC, optD),
                        correctIndex = correctIdx,
                        marks = marks.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun EditSubjectiveDialog(
    question: SubjectiveQuestion,
    isLong: Boolean,
    onDismiss: () -> Unit,
    onSave: (SubjectiveQuestion) -> Unit
) {
    var prompt by remember(question) { mutableStateOf(question.prompt) }
    var marks by remember(question) { mutableStateOf(question.marks.toString()) }
    var answer by remember(question) { mutableStateOf(question.sampleAnswer) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isLong) "Edit Long Question" else "Edit Short Question", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Question Prompt") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = marks,
                    onValueChange = { marks = it.filter { c -> c.isDigit() } },
                    label = { Text("Marks") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = answer, onValueChange = { answer = it }, label = { Text("Answer Key / Rubric") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    question.copy(
                        prompt = prompt,
                        marks = marks.toIntOrNull()?.coerceAtLeast(1) ?: question.marks,
                        sampleAnswer = answer
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
