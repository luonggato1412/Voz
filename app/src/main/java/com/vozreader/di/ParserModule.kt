package com.vozreader.di

import com.vozreader.data.parser.BbCodeParser
import com.vozreader.data.parser.ForumListParser
import com.vozreader.data.parser.InboxParser
import com.vozreader.data.parser.SearchParser
import com.vozreader.data.parser.ThreadDetailParser
import com.vozreader.data.parser.ThreadListParser
import com.vozreader.data.parser.VisitorParser
import com.vozreader.data.parser.VozHtmlParser
import com.vozreader.data.parser.XenForoJsonParser
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ParserModule {

    @Provides
    @Singleton
    fun provideVisitorParser(): VisitorParser = VisitorParser()

    @Provides
    @Singleton
    fun provideBbCodeParser(): BbCodeParser = BbCodeParser()

    @Provides
    @Singleton
    fun provideXenForoJsonParser(): XenForoJsonParser = XenForoJsonParser()

    @Provides
    @Singleton
    fun provideInboxParser(
        visitorParser: VisitorParser,
        bbCodeParser: BbCodeParser,
    ): InboxParser = InboxParser(visitorParser, bbCodeParser)

    @Provides
    @Singleton
    fun provideSearchParser(
        visitorParser: VisitorParser,
    ): SearchParser = SearchParser(visitorParser)

    @Provides
    @Singleton
    fun provideForumListParser(
        visitorParser: VisitorParser,
    ): ForumListParser = ForumListParser(visitorParser)

    @Provides
    @Singleton
    fun provideThreadListParser(
        visitorParser: VisitorParser,
        forumListParser: ForumListParser,
    ): ThreadListParser = ThreadListParser(visitorParser, forumListParser)

    @Provides
    @Singleton
    fun provideThreadDetailParser(
        visitorParser: VisitorParser,
        bbCodeParser: BbCodeParser,
    ): ThreadDetailParser = ThreadDetailParser(visitorParser, bbCodeParser)

    @Provides
    @Singleton
    fun provideVozHtmlParser(
        visitorParser: VisitorParser,
        forumListParser: ForumListParser,
        threadListParser: ThreadListParser,
        threadDetailParser: ThreadDetailParser,
        bbCodeParser: BbCodeParser,
    ): VozHtmlParser = VozHtmlParser(
        visitorParser = visitorParser,
        forumListParser = forumListParser,
        threadListParser = threadListParser,
        threadDetailParser = threadDetailParser,
        bbCodeParser = bbCodeParser,
    )
}
