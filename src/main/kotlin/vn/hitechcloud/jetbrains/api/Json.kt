package vn.hitechcloud.jetbrains.api

/**
 * Small dependency-free JSON reader and writer.
 *
 * Values map to Kotlin types: object -> [Map] (insertion ordered), array -> [List], string -> [String],
 * number -> [Long] when integral and in range, otherwise [Double], true/false -> [Boolean], null -> null.
 * Keeping it in-house means the API layer has no dependency on libraries bundled by a particular IDE.
 */
object Json {
    class ParseException(message: String, val offset: Int) : IllegalArgumentException("$message at offset $offset")

    fun parse(text: String): Any? {
        val parser = Parser(text)
        parser.skipWhitespace()
        val value = parser.readValue()
        parser.skipWhitespace()
        if (!parser.atEnd()) throw ParseException("Unexpected trailing content", parser.pos)
        return value
    }

    /** Serializes [value]. With [indent] > 0 the output is pretty-printed. */
    fun stringify(value: Any?, indent: Int = 0): String = buildString { write(this, value, indent, 0) }

    private fun write(out: StringBuilder, value: Any?, indent: Int, level: Int) {
        when (value) {
            null -> out.append("null")
            is String -> quote(out, value)
            is Boolean -> out.append(value)
            is Int, is Long, is Short, is Byte -> out.append(value.toString())
            is Double -> out.append(formatDouble(value))
            is Float -> out.append(formatDouble(value.toDouble()))
            is Number -> out.append(value.toString())
            is Map<*, *> -> writeContainer(out, '{', '}', value.entries.toList(), indent, level) { entry ->
                quote(out, entry.key.toString())
                out.append(if (indent > 0) ": " else ":")
                write(out, entry.value, indent, level + 1)
            }
            is Iterable<*> -> writeContainer(out, '[', ']', value.toList(), indent, level) { write(out, it, indent, level + 1) }
            is Array<*> -> write(out, value.toList(), indent, level)
            else -> quote(out, value.toString())
        }
    }

    private fun <T> writeContainer(
        out: StringBuilder,
        open: Char,
        close: Char,
        items: List<T>,
        indent: Int,
        level: Int,
        writeItem: (T) -> Unit,
    ) {
        out.append(open)
        if (items.isEmpty()) {
            out.append(close)
            return
        }
        items.forEachIndexed { index, item ->
            if (index > 0) out.append(',')
            if (indent > 0) out.append('\n').append(" ".repeat(indent * (level + 1)))
            writeItem(item)
        }
        if (indent > 0) out.append('\n').append(" ".repeat(indent * level))
        out.append(close)
    }

    private fun formatDouble(value: Double): String {
        require(value.isFinite()) { "JSON cannot represent $value" }
        return if (value == Math.rint(value) && kotlin.math.abs(value) < 1e15) value.toLong().toString() else value.toString()
    }

    private fun quote(out: StringBuilder, s: String) {
        out.append('"')
        for (c in s) {
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                else -> if (c < ' ') out.append(String.format("\\u%04x", c.code)) else out.append(c)
            }
        }
        out.append('"')
    }

    private class Parser(val text: String) {
        var pos = 0
        private var depth = 0

        fun atEnd() = pos >= text.length

        fun skipWhitespace() {
            while (pos < text.length && text[pos] in " \t\r\n") pos++
        }

        fun readValue(): Any? {
            if (atEnd()) throw ParseException("Unexpected end of input", pos)
            return when (val c = text[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) readNumber() else throw ParseException("Unexpected character '$c'", pos)
            }
        }

        private fun enter() {
            if (++depth > MAX_DEPTH) throw ParseException("Nesting too deep", pos)
        }

        private fun readObject(): Map<String, Any?> {
            enter()
            pos++
            val result = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                depth--
                return result
            }
            while (true) {
                skipWhitespace()
                if (peek() != '"') throw ParseException("Expected object key", pos)
                val key = readString()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                result[key] = readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        depth--
                        return result
                    }
                    else -> throw ParseException("Expected ',' or '}'", pos)
                }
            }
        }

        private fun readArray(): List<Any?> {
            enter()
            pos++
            val result = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                depth--
                return result
            }
            while (true) {
                skipWhitespace()
                result.add(readValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        depth--
                        return result
                    }
                    else -> throw ParseException("Expected ',' or ']'", pos)
                }
            }
        }

        private fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) throw ParseException("Unterminated string", pos)
                val c = text[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (atEnd()) throw ParseException("Unterminated escape", pos)
                        when (val e = text[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) throw ParseException("Bad unicode escape", pos)
                                val hex = text.substring(pos, pos + 4)
                                sb.append(hex.toIntOrNull(16)?.toChar() ?: throw ParseException("Bad unicode escape", pos))
                                pos += 4
                            }
                            else -> throw ParseException("Bad escape '\\$e'", pos - 1)
                        }
                    }
                    c < ' ' -> throw ParseException("Control character in string", pos - 1)
                    else -> sb.append(c)
                }
            }
        }

        private fun readNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            if (peek() == '0') {
                pos++
            } else {
                if (peek()?.isDigit() != true) throw ParseException("Bad number", start)
                while (peek()?.isDigit() == true) pos++
            }
            var integral = true
            if (peek() == '.') {
                integral = false
                pos++
                if (peek()?.isDigit() != true) throw ParseException("Bad number", start)
                while (peek()?.isDigit() == true) pos++
            }
            if (peek() == 'e' || peek() == 'E') {
                integral = false
                pos++
                if (peek() == '+' || peek() == '-') pos++
                if (peek()?.isDigit() != true) throw ParseException("Bad number", start)
                while (peek()?.isDigit() == true) pos++
            }
            val token = text.substring(start, pos)
            return if (integral) token.toLongOrNull() ?: token.toDouble() else token.toDouble()
        }

        private fun literal(word: String, value: Any?): Any? {
            if (!text.startsWith(word, pos)) throw ParseException("Unexpected token", pos)
            pos += word.length
            return value
        }

        private fun peek(): Char? = if (pos < text.length) text[pos] else null

        private fun expect(c: Char) {
            if (peek() != c) throw ParseException("Expected '$c'", pos)
            pos++
        }

        companion object {
            const val MAX_DEPTH = 256
        }
    }
}
