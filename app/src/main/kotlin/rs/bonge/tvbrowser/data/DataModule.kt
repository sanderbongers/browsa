package rs.bonge.tvbrowser.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import rs.bonge.tvbrowser.address.EngineSuggestions
import rs.bonge.tvbrowser.address.SuggestionSource
import rs.bonge.tvbrowser.data.bookmarks.BookmarkDao
import rs.bonge.tvbrowser.data.bookmarks.BookmarkDatabase
import rs.bonge.tvbrowser.data.history.HistoryDao
import rs.bonge.tvbrowser.data.history.HistoryDatabase
import rs.bonge.tvbrowser.data.settings.SettingsStore
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun icons(
        @ApplicationContext context: Context,
    ): IconStore = IconStore(context.filesDir.resolve("icons"))

    @Provides
    @Singleton
    fun bookmarkDatabase(
        @ApplicationContext context: Context,
    ): BookmarkDatabase =
        Room
            .databaseBuilder(context, BookmarkDatabase::class.java, BookmarkDatabase.FILE)
            .setDriver(AndroidSQLiteDriver())
            // Without a write-ahead log the database is one complete file, which is what backup copies (SPEC 8.5).
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()

    @Provides
    @Singleton
    fun historyDatabase(
        @ApplicationContext context: Context,
    ): HistoryDatabase =
        Room
            .databaseBuilder(context, HistoryDatabase::class.java, HistoryDatabase.FILE)
            .setDriver(AndroidSQLiteDriver())
            .build()

    @Provides
    fun bookmarks(database: BookmarkDatabase): BookmarkDao = database.bookmarks()

    @Provides
    fun suggestions(engine: EngineSuggestions): SuggestionSource = engine

    @Provides
    fun history(database: HistoryDatabase): HistoryDao = database.history()

    @Provides
    @Singleton
    fun settings(
        @ApplicationContext context: Context,
    ): SettingsStore =
        SettingsStore(
            PreferenceDataStoreFactory.create(
                // A damaged file, say from an interrupted restore, falls back to the defaults instead of failing.
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            ) { context.preferencesDataStoreFile(SettingsStore.NAME) },
        )
}
