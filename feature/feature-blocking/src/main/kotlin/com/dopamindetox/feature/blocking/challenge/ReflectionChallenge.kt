package com.dopamindetox.feature.blocking.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.data.repository.ReflectionRepository
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BgSurface
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.TextTertiary
import com.dopamindetox.core.ui.theme.Typography
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Reflection-Challenge gemäß DESIGN §7.3.
 *
 * Pool aus 5 rotierenden Prompts (DESIGN 7.3 1:1). Mindestlängen:
 *  - EASY:   30 Zeichen
 *  - MEDIUM: 60 Zeichen
 *  - HARD:  120 Zeichen
 *
 * Bei Klick auf "Speichern" wird die Eingabe in [ReflectionRepository]
 * persistiert (Journal Mode liest das später aus). Erst nach
 * erfolgreichem Speichern meldet die View `Success` — andernfalls bleiben
 * wir im Editor (sehr selten, IO-Fehler in Room).
 *
 * Eingabe-Komponente bewusst `BasicTextField` statt `OutlinedTextField`:
 * das System-Keyboard ohne Vorschläge ist hier ein Bonus, und der
 * minimale Look passt zur Friction-Ästhetik.
 */
@Composable
fun ReflectionChallengeView(
    challenge: Challenge.Reflection,
    onResult: (ChallengeResult) -> Unit,
    viewModel: ReflectionChallengeViewModel = hiltViewModel(),
) {
    LaunchedEffect(challenge) {
        viewModel.bind(challenge)
    }

    val state by viewModel.uiState.collectAsState()
    val minChars = state.minChars
    val currentLen = state.response.length
    val canSubmit = currentLen >= minChars && !state.saving

    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = state.prompt,
            style = Typography.bodyL,
            color = TextPrimary,
            textAlign = TextAlign.Start,
        )

        Spacer(Modifier.height(Spacing.md))

        // Editor-Box.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(REFLECTION_BOX_HEIGHT_DP.dp)
                .background(BgSurface, RoundedCornerShape(16.dp))
                .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                .padding(Spacing.md),
        ) {
            BasicTextField(
                value = state.response,
                onValueChange = viewModel::onTextChange,
                textStyle = LocalTextStyle.current.merge(Typography.body).copy(color = TextPrimary),
                cursorBrush = SolidColor(AccentEmber),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (state.response.isEmpty()) {
                        Text(
                            text = "Schreib drauf los — ehrlich, ungeschönt.",
                            style = Typography.body,
                            color = TextTertiary,
                        )
                    }
                    inner()
                },
            )
        }

        Spacer(Modifier.height(Spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "$currentLen / $minChars Zeichen",
                style = Typography.label,
                color = TextSecondary,
            )
        }

        Spacer(Modifier.height(Spacing.lg))

        Button(
            onClick = {
                viewModel.submit { success ->
                    if (success) onResult(ChallengeResult.Success)
                }
            },
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentEmber,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = BgSurface,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            enabled = canSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text(
                text = if (state.saving) "Speichere…" else "Speichern",
                style = Typography.label,
            )
        }
    }
}

private const val REFLECTION_BOX_HEIGHT_DP: Int = 180

/**
 * Pool aus DESIGN §7.3. Wir rotieren über Random-Pick, der pro
 * Bind-Aufruf einmal stabil ist — kein Wechsel mitten in der Eingabe.
 */
internal val REFLECTION_PROMPTS: List<String> = listOf(
    "Was hoffst du gerade zu finden?",
    "Was würdest du jetzt sonst machen, wenn die App nicht zugänglich wäre?",
    "Wie fühlst du dich gerade — in einem Wort?",
    "Was war das letzte, was du *nicht* online erlebt hast?",
    "Wenn du in 10 Minuten zurückblickst — was wünschst du dir, hättest du in dieser Zeit getan?",
)

private fun minCharsFor(difficulty: Difficulty): Int = when (difficulty) {
    Difficulty.EASY -> 30
    Difficulty.MEDIUM -> 60
    Difficulty.HARD -> 120
}

data class ReflectionUiState(
    val prompt: String = REFLECTION_PROMPTS.first(),
    val response: String = "",
    val minChars: Int = 60,
    val packageName: String = "",
    val saving: Boolean = false,
)

@HiltViewModel
class ReflectionChallengeViewModel @Inject constructor(
    private val reflectionRepository: ReflectionRepository,
    @Suppress("unused") private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReflectionUiState())
    val uiState: StateFlow<ReflectionUiState> = _uiState.asStateFlow()

    private val random: Random = Random.Default

    /**
     * Wird vom Composable per LaunchedEffect aufgerufen, sobald die
     * Challenge bekannt ist. Setzt Prompt + MinChars + packageName.
     * Idempotent über Recomposition — wenn wir denselben Challenge-Key
     * sehen, ändern wir nichts.
     */
    fun bind(challenge: Challenge.Reflection) {
        val current = _uiState.value
        val sameChallenge = current.packageName == challenge.packageName &&
            current.minChars == minCharsFor(challenge.difficulty)
        if (sameChallenge && current.prompt.isNotEmpty()) return

        _uiState.value = current.copy(
            prompt = REFLECTION_PROMPTS[random.nextInt(REFLECTION_PROMPTS.size)],
            minChars = minCharsFor(challenge.difficulty),
            packageName = challenge.packageName,
            response = "",
            saving = false,
        )
    }

    fun onTextChange(new: String) {
        _uiState.update { it.copy(response = new) }
    }

    /**
     * Speichert und ruft [onDone] mit `true` zurück, sobald der Insert
     * durch ist. Bei zu kurzer Eingabe (sollte UI nicht zulassen, aber
     * defensiv) ruft `onDone(false)` ohne DB-Write.
     */
    fun submit(onDone: (Boolean) -> Unit) {
        val state = _uiState.value
        if (state.response.length < state.minChars) {
            onDone(false)
            return
        }
        if (state.saving) return

        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                if (state.packageName.isNotEmpty()) {
                    reflectionRepository.add(
                        packageName = state.packageName,
                        prompt = state.prompt,
                        response = state.response,
                    )
                }
                onDone(true)
            } catch (_: Throwable) {
                _uiState.update { it.copy(saving = false) }
                onDone(false)
            }
        }
    }
}
