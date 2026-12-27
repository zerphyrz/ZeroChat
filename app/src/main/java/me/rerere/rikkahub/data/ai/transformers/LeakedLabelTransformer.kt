package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.service.zero.withoutLeakedLabel

/** Keeps a leaked "response" label out of the saved reply, or the model starts copying it. */
object LeakedLabelTransformer : OutputMessageTransformer {
    override suspend fun onGenerationFinish(ctx: TransformerContext, messages: List<UIMessage>): List<UIMessage> =
        messages.map { message ->
            val first = message.parts.indexOfFirst { it is UIMessagePart.Text }
            if (message.role != MessageRole.ASSISTANT || first < 0) return@map message
            message.copy(parts = message.parts.mapIndexed { index, part ->
                if (index == first && part is UIMessagePart.Text) part.copy(text = withoutLeakedLabel(part.text)) else part
            })
        }
}
