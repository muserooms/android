package io.github.muserooms.talk.pictures

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import java.io.File

/** The pictures of the last conversation; they come by the chat. */
internal object PictureFeature : Feature {
    override fun load(context: Context) = conversationPictures.load(File(context.filesDir, ChatPictures.FOLDER))
    override fun commands(scope: FeatureScope) = PictureCommands(conversationPictures.full, guard = scope.checkPaired).all()
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, ChatPictures.FOLDER))
    override suspend fun forgetOwner(context: Context) = load(context)
}
