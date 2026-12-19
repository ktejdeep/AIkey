package com.aikey.keyboard.command

import com.aikey.keyboard.calc.CalcResult
import com.aikey.keyboard.calc.LocalCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    @Test
    fun `shows all suggestions on bare slash and filters by prefix`() {
        val all = CommandParser.parse("/") as CommandParseResult.Autocomplete
        assertEquals(listOf("/calc", "/ai", "/comment", "/ask"), all.suggestions.map { it.trigger })
        assertEquals(1, all.replaceLength)

        val cMatches = CommandParser.parse("Hello /c") as CommandParseResult.Autocomplete
        assertEquals(listOf("/calc", "/comment"), cMatches.suggestions.map { it.trigger })
        assertEquals(2, cMatches.replaceLength)

        val aMatches = CommandParser.parse("/a") as CommandParseResult.Autocomplete
        assertEquals(listOf("/ai", "/ask"), aMatches.suggestions.map { it.trigger })
    }

    @Test
    fun `distinguishes real commands from urls, paths, and unknown commands`() {
        assertEquals(CommandParseResult.None, CommandParser.parse("https://example.com"))
        assertEquals(CommandParseResult.None, CommandParser.parse("foo/bar"))
        assertEquals(CommandParseResult.None, CommandParser.parse("a/calc 2+2"))
        assertEquals(CommandParseResult.None, CommandParser.parse("/unknown"))
        assertEquals(CommandParseResult.None, CommandParser.parse("/unknown arg"))
    }

    @Test
    fun `parses active calc, ai, comment, and ask commands preserving preceding text`() {
        val calc = CommandParser.parse("Total is /calc (10 + 5) * 2") as CommandParseResult.ActiveCommand
        assertEquals(CommandType.CALC, calc.type)
        assertEquals("(10 + 5) * 2", calc.argument)
        assertEquals("/calc (10 + 5) * 2".length, calc.replaceLength)

        val ai = CommandParser.parse("Hi /ai write a short bio") as CommandParseResult.ActiveCommand
        assertEquals(CommandType.AI, ai.type)
        assertEquals("write a short bio", ai.argument)

        val comment = CommandParser.parse("/comment what is the capital of Japan?") as CommandParseResult.ActiveCommand
        assertEquals(CommandType.COMMENT, comment.type)
        assertEquals("what is the capital of Japan?", comment.argument)

        val ask = CommandParser.parse("/ask summarize") as CommandParseResult.ActiveCommand
        assertEquals(CommandType.COMMENT, ask.type)
        assertEquals("/ask", ask.triggerUsed)
        assertEquals("summarize", ask.argument)
    }

    @Test
    fun `newline ends previous command scope`() {
        assertEquals(CommandParseResult.None, CommandParser.parse("/calc 2+2\nnext line"))
        val secondLine = CommandParser.parse("/calc 2+2\n/ai hello") as CommandParseResult.ActiveCommand
        assertEquals(CommandType.AI, secondLine.type)
        assertEquals("hello", secondLine.argument)
    }

    @Test
    fun `space triggers calc only when expression is valid and complete`() {
        // Incomplete expression: Space must NOT execute
        val incomplete = CommandParser.parse("/calc 2 +") as CommandParseResult.ActiveCommand
        assertTrue(LocalCalculator.evaluate(incomplete.argument) is CalcResult.Invalid)

        // Complete expression with preceding text: Space executes and replaces only command range
        val fullBeforeCursor = "Pay /calc 120 * 1.1"
        val complete = CommandParser.parse(fullBeforeCursor) as CommandParseResult.ActiveCommand
        val evalResult = LocalCalculator.evaluate(complete.argument) as CalcResult.Success
        val updated = fullBeforeCursor.dropLast(complete.replaceLength) + "${evalResult.formatted} "
        assertEquals("Pay 132 ", updated)
    }
}
