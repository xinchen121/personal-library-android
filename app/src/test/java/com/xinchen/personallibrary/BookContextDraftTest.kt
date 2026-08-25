package com.xinchen.personallibrary

import com.xinchen.personallibrary.ui.bookContextDraft
import com.xinchen.personallibrary.ui.bookMentionPrefix
import org.junit.Assert.assertEquals
import org.junit.Test

class BookContextDraftTest {
    @Test fun enteringFromBookPrefillsVisibleMention() = assertEquals(
        "@《长安的荔枝》 ",
        bookContextDraft("长安的荔枝", ""),
    )

    @Test fun switchingBooksReplacesAnUntouchedMention() = assertEquals(
        "@《亲密关系》 ",
        bookContextDraft("亲密关系", "@《长安的荔枝》 "),
    )

    @Test fun switchingBooksPreservesQuestionAndUpdatesMention() = assertEquals(
        "@《亲密关系》 介绍一下故事情节",
        bookContextDraft("亲密关系", "@《长安的荔枝》 介绍一下故事情节"),
    )

    @Test fun clearingBookContextRemovesOnlyTheMention() = assertEquals(
        "介绍一下故事情节",
        bookContextDraft(null, "@《长安的荔枝》 介绍一下故事情节"),
    )

    @Test fun mentionUsesBookTitleDelimiters() = assertEquals("@《长安的荔枝》 ", bookMentionPrefix("长安的荔枝"))
}
