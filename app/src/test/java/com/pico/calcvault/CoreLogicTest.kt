package com.pico.calcvault

import com.pico.calcvault.backend.ActivityDumpParser
import com.pico.calcvault.backend.SafetyGuard
import com.pico.calcvault.backend.ShellExitParser
import com.pico.calcvault.calc.CalculatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {

    @Test
    fun calculatorBasicArithmetic() {
        val engine = CalculatorEngine()
        engine.inputDigit("1")
        engine.inputDigit("2")
        engine.inputOperator("+")
        engine.inputDigit("8")
        val res = engine.evaluate()
        assertEquals("20", res.state.display)
        assertEquals("", res.rawInputBeforeEquals)
    }

    @Test
    fun calculatorChainedOperations() {
        val engine = CalculatorEngine()
        engine.inputDigit("5")
        engine.inputOperator("×")
        engine.inputDigit("4")
        engine.inputOperator("-")
        engine.inputDigit("7")
        assertEquals("13", engine.evaluate().state.display)
    }

    @Test
    fun calculatorDivisionByZeroShowsError() {
        val engine = CalculatorEngine()
        engine.inputDigit("9")
        engine.inputOperator("÷")
        engine.inputDigit("0")
        val res = engine.evaluate()
        assertTrue(res.state.hasError)
        assertEquals("错误", res.state.display)
    }

    @Test
    fun calculatorExtractsRawPinBeforeEquals() {
        val engine = CalculatorEngine()
        "2580".forEach { engine.inputDigit(it.toString()) }
        val res = engine.evaluate()
        assertEquals("2580", res.rawInputBeforeEquals)
        assertEquals("2580", res.state.display)
    }

    @Test
    fun calculatorBackspaceAndClear() {
        val engine = CalculatorEngine()
        engine.inputDigit("1")
        engine.inputDigit("2")
        engine.inputDigit("3")
        assertEquals("12", engine.backspace().display)
        assertEquals("0", engine.clearAll().display)
    }

    @Test
    fun activityDumpParserHandlesPicoSpatialMultiWindow() {
        val dump = """
            topResumedActivity=ActivityRecord{98942543 u0 com.picovr.picostreamassistant/.ui.activity.RemoteDisplayActivity t558}
            topResumedActivity=ActivityRecord{2171240 u0 com.pico.mydouyin.spatial/.platform.LaunchActivity t1231}
            topResumedActivity=ActivityRecord{29719290 u0 com.picoxr.systemui/.dock.DockActivity t5}
            topResumedActivity=ActivityRecord{14935479 u0 com.picoxr.launcher/.MainActivity t3}
          ResumedActivity: ActivityRecord{98942543 u0 com.picovr.picostreamassistant/.ui.activity.RemoteDisplayActivity t558}
        """.trimIndent()

        assertTrue(ActivityDumpParser.isPackageResumedInDump(dump, "com.pico.mydouyin.spatial"))
        assertTrue(ActivityDumpParser.isPackageResumedInDump(dump, "com.picovr.picostreamassistant"))
        assertFalse(ActivityDumpParser.isPackageResumedInDump(dump, "com.example.secretapp"))
        // Should not false-match prefix
        assertFalse(ActivityDumpParser.isPackageResumedInDump(dump, "com.pico.mydouyin"))
    }

    @Test
    fun safetyGuardProtectsCriticalPackages() {
        assertTrue(SafetyGuard.isProtected("com.pico.calcvault"))
        assertTrue(SafetyGuard.isProtected("moe.shizuku.privileged.api"))
        assertTrue(SafetyGuard.isProtected("com.picoxr.launcher"))
        assertTrue(SafetyGuard.isProtected("com.picoxr.systemui"))
        assertTrue(SafetyGuard.isProtected("com.android.settings"))
        assertNotNull(SafetyGuard.checkCanHide("com.picoxr.launcher"))
        assertNotNull(SafetyGuard.checkCanHide("bad;pm enable"))

        assertFalse(SafetyGuard.isProtected("com.example.myvrgame"))
        assertNull(SafetyGuard.checkCanHide("com.example.myvrgame"))
    }

    @Test
    fun shellExitParserExtractsCodesAndOutput() {
        val (code0, out0) = ShellExitParser.parse("2000\n__EXIT:0\n")
        assertEquals(0, code0)
        assertEquals("2000", out0)

        val (codeErr, outErr) = ShellExitParser.parse("line1\nline2\n__EXIT:127\n")
        assertEquals(127, codeErr)
        assertEquals("line1\nline2", outErr)

        val (codeMissing, outMissing) = ShellExitParser.parse("no marker here\n")
        assertEquals(-1, codeMissing)
        assertEquals("no marker here", outMissing)
    }
}
