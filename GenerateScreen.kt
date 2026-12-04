package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.AiGenerationState
import com.example.model.ExamLanguage
import com.example.model.QuestionRulesConfig
import com.example.viewmodel.PaperStudioUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenerateScreen(
    state: PaperStudioUiState,
    onUpdateRules: ((QuestionRulesConfig) -> QuestionRulesConfig) -> Unit,
    onGenerateClick: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rules = state.questionRules
    val isLoading = state.aiState is AiGenerationState.Loading

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Material Summary Pill
            val sourcesSummary = buildList {
                if (state.pastedText.isNotBlank()) add("${state.pastedText.length} chars text")
                if (state.pdfState.extractedText.isNotBlank()) add("PDF (${state.pdfState.selectedPagesSummary})")
                if (state.scannedImages.isNotEmpty()) add("${state.scannedImages.size} scan image(s)")
            }
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (sourcesSummary.isEmpty()) "No material attached yet" else "Active Source Material",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (sourcesSummary.isEmpty()) {
                                "Using Class & Subject curriculum. Add text, PDF, or scans in Material tab."
                            } else {
                                sourcesSummary.joinToString("  •  ")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Exam Metadata Card
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Exam Paper Details", style = MaterialTheme.typography.titleLarge)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = rules.classGrade,
                            onValueChange = { v -> onUpdateRules { it.copy(classGrade = v) } },
                            label = { Text("Class / Grade") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("class_grade_input")
                        )
                        OutlinedTextField(
                            value = rules.subject,
                            onValueChange = { v -> onUpdateRules { it.copy(subject = v) } },
                            label = { Text("Subject") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("subject_input")
                        )
                    }

                    OutlinedTextField(
                        value = rules.examTitle,
                        onValueChange = { v -> onUpdateRules { it.copy(examTitle = v) } },
                        label = { Text("Exam Title") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exam_title_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = rules.date,
                            onValueChange = { v -> onUpdateRules { it.copy(date = v) } },
                            label = { Text("Date") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rules.timeAllowed,
                            onValueChange = { v -> onUpdateRules { it.copy(timeAllowed = v) } },
                            label = { Text("Time Allowed") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = rules.totalMarks.toString(),
                            onValueChange = { v ->
                                val parsed = v.filter { it.isDigit() }.toIntOrNull() ?: 0
                                onUpdateRules { it.copy(totalMarks = parsed) }
                            },
                            label = { Text("Total Marks") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onUpdateRules { it.copy(totalMarks = it.calculatedMarks()) } }
                        ) {
                            Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Auto (${rules.calculatedMarks()})")
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paper Language", style = MaterialTheme.typography.labelLarge)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExamLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = rules.language == lang,
                                onClick = { onUpdateRules { it.copy(language = lang) } },
                                label = {
                                    Text(
                                        when (lang) {
                                            ExamLanguage.ENGLISH -> "English"
                                            ExamLanguage.URDU -> "Urdu (RTL Nastaliq)"
                                            ExamLanguage.BILINGUAL -> "Bilingual"
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Question Counts & Attempt Rules Card
            OutlinedCard(
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Question Structure & Attempt Rules", style = MaterialTheme.typography.titleLarge)

                    // MCQs
                    Text("Section A: MCQs", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IntField(
                            label = "MCQs Count",
                            value = rules.mcqCount,
                            onValueChange = { v -> onUpdateRules { it.copy(mcqCount = v.coerceIn(0, 40)) } },
                            modifier = Modifier.weight(1f)
                        )
                        IntField(
                            label = "Marks Each",
                            value = rules.mcqMarksEach,
                            onValueChange = { v -> onUpdateRules { it.copy(mcqMarksEach = v.coerceIn(1, 10)) } },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Short Questions
                    Text("Section B: Short Questions", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IntField(
                            label = "Total Given (Y)",
                            value = rules.shortCount,
                            onValueChange = { v -> onUpdateRules { it.copy(shortCount = v.coerceIn(0, 30)) } },
                            modifier = Modifier.weight(1f)
                        )
                        IntField(
                            label = "Attempt Any (X)",
                            value = rules.shortAttemptCount,
                            onValueChange = { v -> onUpdateRules { it.copy(shortAttemptCount = v.coerceIn(0, 30)) } },
                            modifier = Modifier.weight(1f)
                        )
                        IntField(
                            label = "Marks",
                            value = rules.shortMarksEach,
                            onValueChange = { v -> onUpdateRules { it.copy(shortMarksEach = v.coerceIn(1, 20)) } },
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Long Questions
                    Text("Section C: Long / Essay Questions", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IntField(
                            label = "Total Given (Y)",
                            value = rules.longCount,
                            onValueChange = { v -> onUpdateRules { it.copy(longCount = v.coerceIn(0, 15)) } },
                            modifier = Modifier.weight(1f)
                        )
                        IntField(
                            label = "Attempt Any (X)",
                            value = rules.longAttemptCount,
                            onValueChange = { v -> onUpdateRules { it.copy(longAttemptCount = v.coerceIn(0, 15)) } },
                            modifier = Modifier.weight(1f)
                        )
                        IntField(
                            label = "Marks",
                            value = rules.longMarksEach,
                            onValueChange = { v -> onUpdateRules { it.copy(longMarksEach = v.coerceIn(1, 50)) } },
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    OutlinedTextField(
                        value = rules.customInstructions,
                        onValueChange = { v -> onUpdateRules { it.copy(customInstructions = v) } },
                        label = { Text("Custom AI Instructions") },
                        placeholder = { Text("e.g. Include numerical problems, Bloom's taxonomy application questions...") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_instructions_input")
                    )
                }
            }

            if (state.aiState is AiGenerationState.Error) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.aiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        if (state.aiState.message.contains("Key", ignoreCase = true)) {
                            TextButton(onClick = onOpenSettings) {
                                Text("Settings")
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onGenerateClick,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("generate_paper_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text((state.aiState as AiGenerationState.Loading).statusMessage)
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Generate Exam Paper with Gemini")
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun IntField(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = if (value == 0) "" else value.toString(),
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }
            onValueChange(digits.toIntOrNull() ?: 0)
        },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}
