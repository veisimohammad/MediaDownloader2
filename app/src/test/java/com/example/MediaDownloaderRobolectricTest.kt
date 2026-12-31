package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.AppDatabase
import com.example.data.repository.RoomDownloadRepository
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.MediaCategory
import com.example.ui.navigation.MediaDownloaderRoot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaDownloaderRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `room repository persists and clears completed downloads`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = RoomDownloadRepository(db.downloadDao())
            val item = DownloadItem(
                id = "dl-1",
                url = "https://example.com/demo.mp4",
                fileName = "demo.mp4",
                mimeType = "video/mp4",
                category = MediaCategory.VIDEO,
                totalBytes = 2048L,
                downloadedBytes = 2048L,
                status = DownloadStatus.COMPLETED,
                completedAt = System.currentTimeMillis()
            )
            repo.upsert(item)

            val all = repo.observeAllDownloads().first()
            assertEquals(1, all.size)
            assertEquals("demo.mp4", all.first().fileName)

            repo.clearHistory()
            val afterClear = repo.observeCompletedDownloads().first()
            assertTrue(afterClear.isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `app launches with real home UI and bottom navigation works`() {
        val app = ApplicationProvider.getApplicationContext<MediaDownloaderApp>()
        composeRule.setContent {
            MediaDownloaderRoot(container = app.container)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("url_input_field").assertIsDisplayed()
        composeRule.onNodeWithTag("check_url_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_downloads").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("filter_chip_all").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_history").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("lang_persian_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("choose_folder_button").performScrollTo().assertIsDisplayed()
    }
}
