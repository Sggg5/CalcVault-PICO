package com.pico.calcvault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.calcvault.calc.CalculatorEngine
import com.pico.calcvault.ui.theme.AccentPrimary
import com.pico.calcvault.ui.theme.BgButtonDigit
import com.pico.calcvault.ui.theme.BgButtonUtil
import com.pico.calcvault.ui.theme.BgPrimary
import com.pico.calcvault.ui.theme.BgSurface
import com.pico.calcvault.ui.theme.TextPrimary
import com.pico.calcvault.ui.theme.TextSecondary

private enum class SetupStage {
    NONE,
    ENTER_FIRST,
    CONFIRM_SECOND
}

@Composable
fun CalculatorScreen(
    hasPin: Boolean,
    onSetupPin: (String) -> Unit,
    verifyPin: (String) -> Boolean,
    onUnlockVault: () -> Unit
) {
    val engine = remember { CalculatorEngine() }
    var calcState by remember { mutableStateOf(engine.state) }
    var setupStage by remember(hasPin) {
        mutableStateOf(if (hasPin) SetupStage.NONE else SetupStage.ENTER_FIRST)
    }
    var pendingPin by remember { mutableStateOf("") }
    var setupHint by remember(hasPin) {
        mutableStateOf(
            if (hasPin) "" else "首次使用：输入 4-8 位数字密码后按 ="
        )
    }

    fun handleKey(key: String) {
        when (key) {
            "AC" -> calcState = engine.clearAll()
            "⌫" -> calcState = engine.backspace()
            "±" -> calcState = engine.toggleSign()
            "%" -> calcState = engine.percent()
            "." -> calcState = engine.inputDot()
            "+", "-", "×", "÷" -> calcState = engine.inputOperator(key)
            "=" -> {
                val eval = engine.evaluate()
                val raw = eval.rawInputBeforeEquals
                if (setupStage != SetupStage.NONE) {
                    val isValidPin = raw.length in 4..8 && raw.all { it.isDigit() }
                    if (!isValidPin) {
                        setupHint = "请输入 4-8 位纯数字，再按 ="
                        calcState = engine.clearAll()
                        return
                    }
                    if (setupStage == SetupStage.ENTER_FIRST) {
                        pendingPin = raw
                        setupStage = SetupStage.CONFIRM_SECOND
                        setupHint = "请再次输入相同数字并按 = 确认"
                        calcState = engine.clearAll()
                    } else {
                        if (raw == pendingPin) {
                            onSetupPin(raw)
                            pendingPin = ""
                            setupStage = SetupStage.NONE
                            setupHint = ""
                            calcState = engine.clearAll()
                            onUnlockVault()
                        } else {
                            pendingPin = ""
                            setupStage = SetupStage.ENTER_FIRST
                            setupHint = "两次输入不一致，请重新输入 4-8 位密码并按 ="
                            calcState = engine.clearAll()
                        }
                    }
                    return
                }

                // Normal disguised mode: check PIN silently without revealing vault existence
                if (raw.isNotEmpty() && verifyPin(raw)) {
                    calcState = engine.clearAll()
                    onUnlockVault()
                } else {
                    calcState = eval.state
                }
            }
            else -> calcState = engine.inputDigit(key)
        }
    }

    val rows = remember {
        listOf(
            listOf("AC", "⌫", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "-"),
            listOf("1", "2", "3", "+"),
            listOf("±", "0", ".", "=")
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPrimary)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        val isWide = maxWidth > maxHeight * 1.15f
        val outerMaxHeight = maxHeight
        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 960.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(BgSurface)
                        .padding(28.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    if (setupStage != SetupStage.NONE && setupHint.isNotEmpty()) {
                        Surface(
                            color = AccentPrimary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = setupHint,
                                color = Color(0xFFB7C6FF),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "计算器",
                            color = TextSecondary.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = calcState.expression,
                            color = TextSecondary,
                            fontSize = 20.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = calcState.display,
                            color = TextPrimary,
                            fontSize = when {
                                calcState.display.length > 12 -> 38.sp
                                calcState.display.length > 9 -> 46.sp
                                else -> 58.sp
                            },
                            fontWeight = FontWeight.Light,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End
                        )
                    }
                }

                KeypadGrid(
                    rows = rows,
                    activeOp = calcState.pendingOp,
                    onKey = ::handleKey,
                    buttonHeight = ((outerMaxHeight - 40.dp - 48.dp) / 5f).coerceIn(56.dp, 88.dp),
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(BgSurface)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    if (setupStage != SetupStage.NONE && setupHint.isNotEmpty()) {
                        Surface(
                            color = AccentPrimary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = setupHint,
                                color = Color(0xFFB7C6FF),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = calcState.expression,
                            color = TextSecondary,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = calcState.display,
                            color = TextPrimary,
                            fontSize = when {
                                calcState.display.length > 12 -> 36.sp
                                calcState.display.length > 9 -> 44.sp
                                else -> 56.sp
                            },
                            fontWeight = FontWeight.Light,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                KeypadGrid(
                    rows = rows,
                    activeOp = calcState.pendingOp,
                    onKey = ::handleKey,
                    buttonHeight = 68.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun KeypadGrid(
    rows: List<List<String>>,
    activeOp: String?,
    onKey: (String) -> Unit,
    buttonHeight: Dp,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                for (key in row) {
                    val isEquals = key == "="
                    val isOp = key in setOf("÷", "×", "-", "+")
                    val isUtil = key in setOf("AC", "⌫", "%")
                    val isActiveOp = isOp && key == activeOp

                    val bgColor = when {
                        isEquals -> AccentPrimary
                        isActiveOp -> Color.White
                        isOp -> AccentPrimary.copy(alpha = 0.22f)
                        isUtil -> BgButtonUtil
                        else -> BgButtonDigit
                    }
                    val textColor = when {
                        isEquals -> Color.White
                        isActiveOp -> AccentPrimary
                        isOp -> Color(0xFFAABBFF)
                        else -> TextPrimary
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(buttonHeight)
                            .clip(RoundedCornerShape(18.dp))
                            .background(bgColor)
                            .clickable { onKey(key) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = key,
                            color = textColor,
                            fontSize = if (isOp || isEquals) 28.sp else 23.sp,
                            fontWeight = if (isEquals || isOp) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
