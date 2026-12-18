package app.esenho.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Lexical coloring preserves the original text and UTF-16 cursor offsets. */
class JavaScriptHighlight(
    private val colors: JavaScriptSyntaxColors = ActiveEditorThemeState.current.syntax,
) : VisualTransformation {
    private val tokens=Regex("""//[^\n]*|/\*[\s\S]*?\*/|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`(?:\\.|[^`\\])*`|\b(?:const|let|var|if|else|for|while|function|return|throw|new|try|catch|finally|class|extends|of|in|typeof|switch|case|break|continue|async|await)\b|\b(?:true|false|null|undefined)\b|\b(?:0x[\da-fA-F]+|\d+(?:\.\d+)?(?:e[+-]?\d+)?)\b|[\p{L}_$][\p{L}\p{N}_$]*(?=\s*\()|\besenho\b""")
    override fun filter(text: AnnotatedString): TransformedText {
        if(text.length>200_000)return TransformedText(text,OffsetMapping.Identity)
        val result=AnnotatedString.Builder(text)
        tokens.findAll(text.text).forEach { token ->
            val v=token.value
            val color=when {
                v.startsWith("//") || v.startsWith("/*") -> colors.comment
                v.startsWith("\"") || v.startsWith("'") || v.startsWith("`") -> colors.string
                v.first().isDigit() || v in listOf("true","false","null","undefined") -> colors.literal
                v=="esenho" -> colors.api
                v in setOf("const","let","var","if","else","for","while","function","return","throw","new","try","catch","finally","class","extends","of","in","typeof","switch","case","break","continue","async","await") -> colors.keyword
                else -> colors.identifier
            }
            result.addStyle(SpanStyle(color=color),token.range.first,token.range.last+1)
        }
        return TransformedText(result.toAnnotatedString(),OffsetMapping.Identity)
    }
}
