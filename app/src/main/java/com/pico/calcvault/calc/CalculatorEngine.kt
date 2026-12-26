package com.pico.calcvault.calc

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

data class CalcState(
    val display: String = "0",
    val expression: String = "",
    val accumulator: BigDecimal? = null,
    val pendingOp: String? = null,
    val resetOnNextDigit: Boolean = false,
    val hasError: Boolean = false
)

data class EvalResult(
    val state: CalcState,
    val rawInputBeforeEquals: String
)

class CalculatorEngine {
    var state: CalcState = CalcState()
        private set

    fun inputDigit(digit: String): CalcState {
        if (digit.length != 1 || !digit[0].isDigit()) return state
        state = when {
            state.hasError -> CalcState(display = digit)
            state.resetOnNextDigit -> state.copy(
                display = digit,
                resetOnNextDigit = false
            )
            state.display == "0" -> state.copy(display = digit)
            state.display.replace("-", "").replace(".", "").length >= 15 -> state
            else -> state.copy(display = state.display + digit)
        }
        return state
    }

    fun inputDot(): CalcState {
        state = when {
            state.hasError -> CalcState(display = "0.")
            state.resetOnNextDigit -> state.copy(display = "0.", resetOnNextDigit = false)
            state.display.contains(".") -> state
            else -> state.copy(display = state.display + ".")
        }
        return state
    }

    fun clearAll(): CalcState {
        state = CalcState()
        return state
    }

    fun backspace(): CalcState {
        if (state.hasError || state.resetOnNextDigit) {
            state = state.copy(display = "0", hasError = false, resetOnNextDigit = false)
            return state
        }
        val next = state.display.dropLast(1)
        state = state.copy(
            display = if (next.isEmpty() || next == "-") "0" else next
        )
        return state
    }

    fun toggleSign(): CalcState {
        if (state.hasError || state.display == "0") return state
        val next = if (state.display.startsWith("-")) {
            state.display.removePrefix("-")
        } else {
            "-${state.display}"
        }
        state = state.copy(display = next)
        return state
    }

    fun percent(): CalcState {
        if (state.hasError) return state
        val current = state.display.toBigDecimalOrNull() ?: return state
        val divided = current.divide(BigDecimal(100), MathContext.DECIMAL64)
        state = state.copy(display = formatNumber(divided), resetOnNextDigit = true)
        return state
    }

    fun inputOperator(op: String): CalcState {
        if (op !in SUPPORTED_OPS) return state
        if (state.hasError) {
            state = CalcState()
            return state
        }
        val current = state.display.toBigDecimalOrNull() ?: BigDecimal.ZERO
        if (state.accumulator != null && state.pendingOp != null && !state.resetOnNextDigit) {
            val result = compute(state.accumulator!!, current, state.pendingOp!!)
            if (result == null) {
                state = CalcState(display = "错误", hasError = true)
                return state
            }
            val formatted = formatNumber(result)
            state = CalcState(
                display = formatted,
                expression = "$formatted $op",
                accumulator = result,
                pendingOp = op,
                resetOnNextDigit = true
            )
        } else {
            val formatted = formatNumber(current)
            state = state.copy(
                expression = "$formatted $op",
                accumulator = current,
                pendingOp = op,
                resetOnNextDigit = true
            )
        }
        return state
    }

    fun evaluate(): EvalResult {
        val rawBefore = if (state.pendingOp == null && !state.hasError) state.display else ""
        if (state.hasError) {
            state = CalcState()
            return EvalResult(state, rawBefore)
        }
        val acc = state.accumulator
        val op = state.pendingOp
        if (acc == null || op == null) {
            val current = state.display.toBigDecimalOrNull()
            val formatted = if (current != null) formatNumber(current) else state.display
            state = CalcState(
                display = formatted,
                expression = "",
                resetOnNextDigit = true
            )
            return EvalResult(state, rawBefore)
        }
        val rhs = state.display.toBigDecimalOrNull() ?: BigDecimal.ZERO
        val result = compute(acc, rhs, op)
        if (result == null) {
            state = CalcState(display = "错误", expression = "", hasError = true)
            return EvalResult(state, "")
        }
        val formatted = formatNumber(result)
        val expr = "${formatNumber(acc)} $op ${formatNumber(rhs)} ="
        state = CalcState(
            display = formatted,
            expression = expr,
            accumulator = null,
            pendingOp = null,
            resetOnNextDigit = true
        )
        return EvalResult(state, "")
    }

    private fun compute(lhs: BigDecimal, rhs: BigDecimal, op: String): BigDecimal? {
        return when (op) {
            "+" -> lhs.add(rhs, MathContext.DECIMAL64)
            "-" -> lhs.subtract(rhs, MathContext.DECIMAL64)
            "×" -> lhs.multiply(rhs, MathContext.DECIMAL64)
            "÷" -> {
                if (rhs.compareTo(BigDecimal.ZERO) == 0) {
                    null
                } else {
                    lhs.divide(rhs, 12, RoundingMode.HALF_UP)
                }
            }
            else -> rhs
        }
    }

    private fun formatNumber(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        val normalized = if (stripped.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else stripped
        val plain = normalized.toPlainString()
        return if (plain.length > 16) {
            normalized.round(MathContext(10)).stripTrailingZeros().toString()
        } else {
            plain
        }
    }

    companion object {
        private val SUPPORTED_OPS = setOf("+", "-", "×", "÷")
    }
}
