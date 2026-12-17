package eu.kanade.tachiyomi.di

import android.app.Application
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import aniyomi.core.common.torrent.TorrentServerApi
import aniyomi.core.common.torrent.TorrentServerUtils
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import data.History
import data.Mangas
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.domain.track.anime.store.DelayedAnimeTrackingStore
import eu.kanade.domain.track.manga.store.DelayedMangaTrackingStore
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.cache.AnimeBackgroundCache
import eu.kanade.tachiyomi.data.cache.AnimeCoverCache
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.cache.MangaCoverCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadProvider
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadCache
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadProvider
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.network.JavaScriptEngine
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.anime.AndroidAnimeSourceManager
import eu.kanade.tachiyomi.source.manga.AndroidMangaSourceManager
import eu.kanade.tachiyomi.ui.player.ExternalIntents
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import nl.adaptivity.xmlutil.XmlDeclMode.Charset
import nl.adaptivity.xmlutil.core.XmlVersion
import nl.adaptivity.xmlutil.serialization.XML
import tachiyomi.core.common.storage.AndroidStorageFolderProvider
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.mi.data.AnimeDatabase
import tachiyomi.source.local.entries.anime.LocalAnimeFetchTypeManager
import tachiyomi.source.local.image.anime.LocalAnimeBackgroundManager
import tachiyomi.source.local.image.anime.LocalAnimeCoverManager
import tachiyomi.source.local.image.anime.LocalEpisodeThumbnailManager
import tachiyomi.source.local.image.manga.LocalMangaCoverManager
import tachiyomi.source.local.io.anime.LocalAnimeSourceFileSystem
import tachiyomi.source.local.io.manga.LocalMangaSourceFileSystem
import uy.kohesive.injekt.api.InjektModule
import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get

class AppModule(val app: Application) : InjektModule {

    override fun InjektRegistrar.registerInjectables() {
        addSingleton(app)

        val sqlDriverManga = AndroidSqliteDriver(
            schema = Database.Schema,
            context = app,
            name = "tachiyomi.db",
            factory = if (BuildConfig.DEBUG && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Support database inspector in Android Studio
                FrameworkSQLiteOpenHelperFactory()
            } else {
                RequerySQLiteOpenHelperFactory()
            },
            callback = object : AndroidSqliteDriver.Callback(Database.Schema) {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    setPragma(db, "foreign_keys = ON")
                    setPragma(db, "journal_mode = WAL")
                    setPragma(db, "synchronous = NORMAL")
                    try {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS manga_activity_log(
                                manga_id INTEGER NOT NULL,
                                day_epoch INTEGER NOT NULL,
                                duration_ms INTEGER NOT NULL DEFAULT 0,
                                title TEXT NOT NULL DEFAULT '',
                                author TEXT,
                                thumbnail_url TEXT,
                                PRIMARY KEY(manga_id, day_epoch)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS manga_activity_log_day_epoch_index ON manga_activity_log(day_epoch)",
                        )
                    } catch (_: Throwable) {}
                }

                private fun setPragma(db: SupportSQLiteDatabase, pragma: String) {
                    val cursor = db.query("PRAGMA $pragma")
                    cursor.moveToFirst()
                    cursor.close()
                }
            },
        )

        val sqlDriverAnime = AndroidSqliteDriver(
            schema = AnimeDatabase.Schema,
            context = app,
            name = "tachiyomi.animedb",
            factory = if (BuildConfig.DEBUG && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Support database inspector in Android Studio
                FrameworkSQLiteOpenHelperFactory()
            } else {
                RequerySQLiteOpenHelperFactory()
            },
            callback = object : AndroidSqliteDriver.Callback(AnimeDatabase.Schema) {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    setPragma(db, "foreign_keys = ON")
                    setPragma(db, "journal_mode = WAL")
                    setPragma(db, "synchronous = NORMAL")
                    try {
                        db.execSQL("ALTER TABLE animes ADD COLUMN memo BLOB NOT NULL DEFAULT x'7b7d'")
                    } catch (_: Throwable) {}
                    try {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS anime_activity_log(
                                anime_id INTEGER NOT NULL,
                                day_epoch INTEGER NOT NULL,
                                duration_ms INTEGER NOT NULL DEFAULT 0,
                                title TEXT NOT NULL DEFAULT '',
                                author TEXT,
                                thumbnail_url TEXT,
                                PRIMARY KEY(anime_id, day_epoch)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS anime_activity_log_day_epoch_index ON anime_activity_log(day_epoch)",
                        )
                    } catch (_: Throwable) {}
                    try {
                        db.execSQL("ALTER TABLE episodes ADD COLUMN memo BLOB NOT NULL DEFAULT x'7b7d'")
                    } catch (_: Throwable) {}
                    try {
                        db.execSQL("DROP VIEW IF EXISTS animelibView")
                        db.execSQL("""
                            CREATE VIEW animelibView AS
                            SELECT
                                M.*,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.total, 0)
                                    WHEN 0 THEN coalesce(ASS.child_count, 0)
                                END AS totalCount,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.seenCount, 0)
                                    WHEN 0 THEN coalesce(ASS.fully_seen_seasons, 0)
                                END AS seenCount,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.latestUpload, 0)
                                    WHEN 0 THEN coalesce(ASS.max_latest_upload, 0)
                                END AS latestUpload,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.fetchedAt, 0)
                                    WHEN 0 THEN coalesce(ASS.max_fetched_at, 0)
                                END AS episodeFetchedAt,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(AHS.lastSeen, 0)
                                    WHEN 0 THEN coalesce(ASS.max_last_seen, 0)
                                END AS lastSeen,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.bookmarkCount, 0)
                                    WHEN 0 THEN coalesce(ASS.total_bookmarks, 0)
                                END AS bookmarkCount,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.fillermarkCount, 0)
                                    WHEN 0 THEN coalesce(ASS.total_fillermarks, 0)
                                END AS fillermarkCount,
                                coalesce(MC.category_id, 0) AS category
                            FROM animes M
                            LEFT JOIN episodestatsView AS ES ON M._id = ES.anime_id
                            LEFT JOIN animehistorystatsView AS AHS ON M._id = AHS.anime_id
                            LEFT JOIN animes_categories AS MC ON MC.anime_id = M._id
                            LEFT JOIN animeseasonstatsView AS ASS ON M._id = ASS.parent_id
                            WHERE M.favorite = 1;
                        """.trimIndent())
                        db.execSQL("DROP VIEW IF EXISTS animeseasonsView")
                        db.execSQL("""
                            CREATE VIEW animeseasonsView AS
                            SELECT
                                M.*,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.total, 0)
                                    WHEN 0 THEN coalesce(ASS.child_count, 0)
                                END AS totalCount,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.seenCount, 0)
                                    WHEN 0 THEN coalesce(ASS.fully_seen_seasons, 0)
                                END AS seenCount,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.latestUpload, 0)
                                    WHEN 0 THEN coalesce(ASS.max_latest_upload, 0)
                                END AS latestUpload,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.fetchedAt, 0)
                                    WHEN 0 THEN coalesce(ASS.max_fetched_at, 0)
                                END AS episodeFetchedAt,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(AHS.lastSeen, 0)
                                    WHEN 0 THEN coalesce(ASS.max_last_seen, 0)
                                END AS lastSeen,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.bookmarkCount, 0)
                                    WHEN 0 THEN coalesce(ASS.total_bookmarks, 0)
                                END AS bookmarkCount,
                                CASE M.fetch_type
                                    WHEN 1 THEN coalesce(ES.fillermarkCount, 0)
                                    WHEN 0 THEN coalesce(ASS.total_fillermarks, 0)
                                END AS fillermarkCount
                            FROM animes AS M
                            LEFT JOIN episodestatsView AS ES
                            ON M._id = ES.anime_id
                            LEFT JOIN animehistorystatsView AS AHS
                            ON M._id = AHS.anime_id
                            LEFT JOIN animeseasonstatsView AS ASS
                            ON M._id = ASS.parent_id
                            WHERE M.parent_id IS NOT NULL;
                        """.trimIndent())
                    } catch (e: Throwable) {
                        // Ignore if tables not yet created
                    }
                }
                private fun setPragma(db: SupportSQLiteDatabase, pragma: String) {
                    val cursor = db.query("PRAGMA $pragma")
                    cursor.moveToFirst()
                    cursor.close()
                }
            },
        )

        addSingletonFactory {
            Database(
                driver = sqlDriverManga,
                historyAdapter = History.Adapter(
                    last_readAdapter = DateColumnAdapter,
                ),
                mangasAdapter = Mangas.Adapter(
                    genreAdapter = StringListColumnAdapter,
                    update_strategyAdapter = MangaUpdateStrategyColumnAdapter,
                ),
            )
        }

        addSingletonFactory {
            AnimeDatabase(
                driver = sqlDriverAnime,
                animehistoryAdapter = Animehistory.Adapter(
                    last_seenAdapter = DateColumnAdapter,
                ),
                animesAdapter = Animes.Adapter(
                    genreAdapter = StringListColumnAdapter,
                    update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
                    fetch_typeAdapter = FetchTypeColumnAdapter,
                    memoAdapter = MemoColumnAdapter,
                ),
                episodesAdapter = Episodes.Adapter(
                    memoAdapter = MemoColumnAdapter,
                ),
            )
        }

        addSingletonFactory<MangaDatabaseHandler> {
            AndroidMangaDatabaseHandler(
                get(),
                sqlDriverManga,
            )
        }

        addSingletonFactory<AnimeDatabaseHandler> {
            AndroidAnimeDatabaseHandler(
                get(),
                sqlDriverAnime,
            )
        }

        addSingletonFactory {
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            }
        }
        addSingletonFactory {
            XML {
                defaultPolicy {
                    ignoreUnknownChildren()
                }
                autoPolymorphic = true
                xmlDeclMode = Charset
                indent = 2
                xmlVersion = XmlVersion.XML10
            }
        }
        addSingletonFactory<ProtoBuf> {
            ProtoBuf
        }

        addSingletonFactory { ChapterCache(app, get()) }

        addSingletonFactory { MangaCoverCache(app) }
        addSingletonFactory { AnimeCoverCache(app) }
        addSingletonFactory { AnimeBackgroundCache(app) }

        addSingletonFactory { NetworkHelper(app, get()) }
        addSingletonFactory { JavaScriptEngine(app) }

        addSingletonFactory<MangaSourceManager> { AndroidMangaSourceManager(app, get(), get()) }
        addSingletonFactory<AnimeSourceManager> { AndroidAnimeSourceManager(app, get(), get()) }

        addSingletonFactory { MangaExtensionManager(app) }
        addSingletonFactory { AnimeExtensionManager(app) }

        addSingletonFactory { MangaDownloadProvider(app) }
        addSingletonFactory { MangaDownloadManager(app) }
        addSingletonFactory { MangaDownloadCache(app) }

        addSingletonFactory { AnimeDownloadProvider(app) }
        addSingletonFactory { AnimeDownloadManager(app) }
        addSingletonFactory { AnimeDownloadCache(app) }

        addSingletonFactory { TrackerManager(app) }
        addSingletonFactory { DelayedAnimeTrackingStore(app) }
        addSingletonFactory { DelayedMangaTrackingStore(app) }

        addSingletonFactory { ImageSaver(app) }

        addSingletonFactory { AndroidStorageFolderProvider(app) }

        addSingletonFactory { LocalMangaSourceFileSystem(get()) }
        addSingletonFactory { LocalMangaCoverManager(app, get()) }

        addSingletonFactory { LocalAnimeSourceFileSystem(get()) }
        addSingletonFactory { LocalAnimeBackgroundManager(app, get()) }
        addSingletonFactory { LocalAnimeCoverManager(app, get()) }
        addSingletonFactory { LocalAnimeFetchTypeManager(app, get()) }
        addSingletonFactory { LocalEpisodeThumbnailManager(app, get()) }

        addSingletonFactory { StorageManager(app, get()) }

        addSingletonFactory { ExternalIntents() }

        addSingletonFactory { TorrentServerApi(get(), get()) }
        addSingletonFactory { TorrentServerUtils(get(), get()) }

        // Asynchronously init expensive components for a faster cold start
        ContextCompat.getMainExecutor(app).execute {
            get<NetworkHelper>()

            get<MangaSourceManager>()
            get<AnimeSourceManager>()

            get<Database>()
            get<AnimeDatabase>()

            get<MangaDownloadManager>()
            get<AnimeDownloadManager>()
        }
    }
}
