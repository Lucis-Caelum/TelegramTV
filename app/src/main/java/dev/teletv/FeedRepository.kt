package dev.teletv

import org.drinkless.tdlib.TdApi

/**
 * A Telegram message as it should appear in the conversation.
 * Messages with the same mediaAlbumId are represented as one post with several attachments.
 */
data class FeedEntry(
    val key: String,
    val albumId: Long,
    val post: PostItem,
    val mediaItems: List<PostItem>,
    val sourceMessageIds: Set<Long>,
    val authorSignature: String,
    val viewCount: Int,
    val commentCount: Int,
    val hasComments: Boolean = false,
    val isOutgoing: Boolean = false
)

fun Td.mapFeedMessage(chatId: Long, message: TdApi.Message): FeedEntry? {
    val post = mapMessage(chatId, message) ?: return null
    val hasMedia = post.mediaFileId > 0 || post.previewFileId > 0
    return FeedEntry(
        key = if (message.mediaAlbumId != 0L) "album-${message.mediaAlbumId}" else "message-${message.id}",
        albumId = message.mediaAlbumId,
        post = post,
        mediaItems = if (hasMedia) listOf(post) else emptyList(),
        sourceMessageIds = setOf(message.id),
        authorSignature = message.authorSignature.orEmpty().ifBlank { if (message.isOutgoing) "Вы" else "" },
        viewCount = message.interactionInfo?.viewCount ?: 0,
        commentCount = message.interactionInfo?.replyInfo?.replyCount ?: 0,
        hasComments = message.interactionInfo?.replyInfo != null,
        isOutgoing = message.isOutgoing
    )
}

/**
 * TDLib may return fewer messages than requested even when older history exists.
 * The caller must continue paging until a request adds no new message IDs.
 */
suspend fun Td.loadFeedPage(
    chatId: Long,
    fromMessageId: Long = 0L,
    limit: Int = 50
): List<FeedEntry> {
    val result = request(TdApi.GetChatHistory().apply {
        this.chatId = chatId
        this.fromMessageId = fromMessageId
        offset = 0
        this.limit = limit.coerceIn(1, 100)
        onlyLocal = false
    })
    return mergeFeedEntries(result.messages.mapNotNull { mapFeedMessage(chatId, it) })
}

suspend fun Td.loadCommentThread(
    channelChatId: Long,
    messageId: Long,
    limit: Int = 50
): List<PostItem> {
    val result = request(TdApi.GetMessageThreadHistory().apply {
        chatId = channelChatId
        this.messageId = messageId
        fromMessageId = 0L
        offset = 0
        this.limit = limit.coerceIn(1, 100)
    })
    return result.messages
        .mapNotNull { message -> mapMessage(message.chatId, message) }
        .sortedBy { it.messageId }
}

suspend fun Td.searchFeedPage(
    chatId: Long,
    query: String,
    limit: Int = 50
): List<FeedEntry> {
    if (query.isBlank()) return loadFeedPage(chatId, limit = limit)
    val result = request(TdApi.SearchChatMessages().apply {
        this.chatId = chatId
        this.query = query.trim()
        fromMessageId = 0
        offset = 0
        this.limit = limit.coerceIn(1, 100)
        filter = TdApi.SearchMessagesFilterEmpty()
    })
    return mergeFeedEntries(result.messages.mapNotNull { mapFeedMessage(chatId, it) })
}

/** Merge album messages into a single Telegram-style post without losing their message IDs. */
fun mergeFeedEntries(entries: List<FeedEntry>): List<FeedEntry> {
    if (entries.isEmpty()) return emptyList()
    return entries
        .groupBy { it.key }
        .values
        .map { group ->
            if (group.size == 1) {
                group.first()
            } else {
                val ordered = group.sortedBy { it.post.messageId }
                val captioned = ordered.firstOrNull { it.post.text.isNotBlank() } ?: ordered.first()
                val attachments = ordered
                    .flatMap { it.mediaItems }
                    .distinctBy { if (it.mediaFileId > 0) it.mediaFileId else it.messageId }
                captioned.copy(
                    post = captioned.post.copy(date = ordered.maxOf { it.post.date }),
                    mediaItems = attachments,
                    sourceMessageIds = ordered.flatMap { it.sourceMessageIds }.toSet(),
                    authorSignature = ordered.firstOrNull { it.authorSignature.isNotBlank() }?.authorSignature.orEmpty(),
                    viewCount = ordered.maxOf { it.viewCount },
                    commentCount = ordered.maxOf { it.commentCount }
                )
            }
        }
        .sortedWith(compareByDescending<FeedEntry> { it.post.date }.thenByDescending { it.post.messageId })
}
