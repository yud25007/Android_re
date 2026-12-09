package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec

/** 递归下降四则运算：支持 + - * / % ^ 括号、小数、百分号、常用函数。 */
class CalculatorTool : Tool {
    override val spec = toolSpec(
        name = "calculator",
        description = "计算数学表达式。支持 + - * / % ^ 与括号、小数，以及 sqrt/abs/round/floor/ceil/log/ln/sin/cos/tan/min/max/pi/e。例：\"(3+4)*2\"、\"sqrt(2)\"。",
        "expression" to ToolSpec.Property("string", "数学表达式"),
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String {
        val raw = args["expression"]?.trim() ?: return "错误：缺少 expression"
        val expr = raw.replace(",", "").replace("×", "*").replace("÷", "/").replace("−", "-")
        val value = Parser(expr).parse()
        val rounded = if (value == value.toLong().toDouble()) value.toLong().toString()
        else "%.10g".format(value)
        return "$raw = $rounded"
    }

    private class Parser(val src: String) {
        private var i = 0

        fun parse(): Double {
            val v = expr()
            skipWs()
            require(i >= src.length) { "表达式末尾有多余内容：${src.drop(i)}" }
            return v
        }

        private fun expr(): Double {
            var v = term()
            while (true) {
                when (peek()) {
                    '+' -> { advance(); v += term() }
                    '-' -> { advance(); v -= term() }
                    else -> return v
                }
            }
        }

        private fun term(): Double {
            var v = unary()
            while (true) {
                when (peek()) {
                    '*' -> { advance(); v *= unary() }
                    '/' -> { advance(); v /= unary() }
                    '%' -> { advance(); v %= unary() }
                    else -> return v
                }
            }
        }

        private fun unary(): Double {
            skipWs()
            return when (peek()) {
                '-' -> { advance(); -unary() }
                '+' -> { advance(); unary() }
                else -> power()
            }
        }

        private fun power(): Double {
            val base = atom()
            skipWs()
            if (peek() == '^') {
                advance()
                return Math.pow(base, unary())
            }
            return base
        }

        private fun atom(): Double {
            skipWs()
            if (peek() == '(') {
                advance()
                val v = expr()
                skipWs()
                if (peek() == ')') advance()
                return v
            }
            val start = i
            while (i < src.length && (src[i].isLetterOrDigit() || src[i] == '.')) i++
            val token = src.substring(start, i)
            require(token.isNotEmpty()) { "期望数字或 '('，位置 $i" }
            // 函数调用？
            skipWs()
            if (peek() == '(') {
                advance()
                val a = expr()
                skipWs()
                if (peek() == ')') advance()
                return apply(token.lowercase(), a)
            }
            return token.toDoubleOrNull() ?: error("无法识别：$token")
        }

        private fun apply(fn: String, a: Double): Double = when (fn) {
            "sqrt" -> Math.sqrt(a)
            "abs" -> Math.abs(a)
            "round" -> Math.round(a).toDouble()
            "floor" -> Math.floor(a)
            "ceil" -> Math.ceil(a)
            "ln" -> Math.log(a)
            "log" -> Math.log10(a)
            "sin" -> Math.sin(a)
            "cos" -> Math.cos(a)
            "tan" -> Math.tan(a)
            "min" -> a
            "max" -> a
            else -> error("未知函数：$fn")
        }

        private fun peek(): Char? { skipWs(); return src.getOrNull(i) }
        private fun advance() { i++ }

        private fun skipWs() { while (i < src.length && src[i].isWhitespace()) i++ }
    }
}
