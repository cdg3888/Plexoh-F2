package com.cdgapp.plexoh.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlexohDownloadsFolderScannerTest {
    @Test
    fun pathIdentityDistinguishesDifferentFilesWithSameNameAndSize() {
        val first = PlexohDownloadsFolderScanner.buildPathIdentity("/storage/emulated/0/Download/Plexoh/a/video.mp4")
        val second = PlexohDownloadsFolderScanner.buildPathIdentity("/storage/emulated/0/Download/Plexoh/b/video.mp4")

        assertFalse(first == second)
    }

    @Test
    fun pathIdentityNormalizesFilePathAndFileUriToSameIdentity() {
        val path = "/storage/emulated/0/Download/Plexoh/video.mp4"
        val fromPath = PlexohDownloadsFolderScanner.buildPathIdentity(path)
        val fromUri = PlexohDownloadsFolderScanner.buildPathIdentity("file://$path")

        assertEquals(fromPath, fromUri)
    }

    @Test
    fun pathIdentityMapsPrimaryExternalStorageSafDocumentToFilesystemPath() {
        val path = "/storage/emulated/0/Download/Plexoh/song.mp3"
        val safUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload%2FPlexoh/document/primary%3ADownload%2FPlexoh%2Fsong.mp3"
        assertEquals(PlexohDownloadsFolderScanner.buildPathIdentity(path), PlexohDownloadsFolderScanner.buildPathIdentity(safUri))
    }

    @Test
    fun physicalPathHintUnifiesMediaStoreAndFilesystemRepresentations() {
        val path = "/storage/emulated/0/Download/Plexoh/video.mp4"
        assertEquals(
            PlexohDownloadsFolderScanner.buildPathIdentity(path),
            PlexohDownloadsFolderScanner.buildPathIdentity("content://media/external/video/media/42", physicalPathHint = path)
        )
    }

    @Test
    fun pathIdentityKeepsDistinctContentUrisSeparate() {
        val first = PlexohDownloadsFolderScanner.buildPathIdentity("content://provider/document/primary%3ADownload%2FPlexoh%2Fa.mp4")
        val second = PlexohDownloadsFolderScanner.buildPathIdentity("content://provider/document/primary%3ADownload%2FPlexoh%2Fb.mp4")

        assertFalse(first == second)
    }

    @Test
    fun deduplicateDiscoveredFilesKeepsHighestPriorityRepresentationOfSamePhysicalFile() {
        val path = "/storage/emulated/0/Download/Plexoh/song.mp3"
        val filesystem = DiscoveredDownloadFile(
            pathOrUri = path,
            displayName = "song.mp3",
            sizeBytes = 120L,
            lastModifiedMillis = 1L,
            mimeType = "audio/mpeg",
            batchFolderName = null,
            sourcePriority = 3
        )
        val mediaStore = DiscoveredDownloadFile(
            pathOrUri = "content://media/external/audio/media/42",
            displayName = "song.mp3",
            sizeBytes = 120L,
            lastModifiedMillis = 1L,
            mimeType = "audio/mpeg",
            batchFolderName = null,
            sourcePriority = 2,
            physicalPathHint = path
        )

        val result = PlexohDownloadsFolderScanner.deduplicateDiscoveredFiles(listOf(filesystem, mediaStore))

        assertEquals(1, result.size)
        assertEquals(mediaStore.pathOrUri, result.single().pathOrUri)
    }

    @Test
    fun deduplicateDiscoveredFilesKeepsDifferentPhysicalFilesWithSameNameAndSize() {
        fun file(path: String) = DiscoveredDownloadFile(
            pathOrUri = path,
            displayName = "video.mp4",
            sizeBytes = 500L,
            lastModifiedMillis = 1L,
            mimeType = "video/mp4",
            batchFolderName = null,
            sourcePriority = 1
        )

        val result = PlexohDownloadsFolderScanner.deduplicateDiscoveredFiles(
            listOf(
                file("/storage/emulated/0/Download/Plexoh/a/video.mp4"),
                file("/storage/emulated/0/Download/Plexoh/b/video.mp4")
            )
        )

        assertEquals(2, result.size)
    }

    private fun libraryRow(
        id: String,
        path: String?,
        createdAtMillis: Long,
        title: String = "song.mp3",
        sizeBytes: Long = 100L
    ) = com.cdgapp.plexoh.data.local.DownloadItemEntity(
        id = id,
        sourceUrl = "local://$id",
        title = title,
        localFilePath = path,
        format = title.substringAfterLast('.', "mp3"),
        resolution = "MP3",
        sizeBytes = sizeBytes,
        category = "MUSIC",
        status = "COMPLETED",
        progress = 100,
        createdAtMillis = createdAtMillis
    )

    @Test
    fun libraryRowsWithSameCanonicalLocationShowOnlyNewestRecord() {
        val path = "/storage/emulated/0/Download/Plexoh/song.mp3"
        val rows = listOf(
            libraryRow("older", path, createdAtMillis = 1L),
            libraryRow("newer", "file://$path", createdAtMillis = 2L)
        )

        val result = PlexohDownloadsFolderScanner.deduplicateLibraryRowsByLocation(rows)

        assertEquals(1, result.size)
        assertEquals("newer", result.single().id)
    }

    @Test
    fun libraryRowsWithDifferentLocationsRemainDistinctEvenWithSameNameAndSize() {
        val rows = listOf(
            libraryRow("first", "/storage/emulated/0/Download/Plexoh/a/song.mp3", createdAtMillis = 2L),
            libraryRow("second", "/storage/emulated/0/Download/Plexoh/b/song.mp3", createdAtMillis = 1L)
        )

        val result = PlexohDownloadsFolderScanner.deduplicateLibraryRowsByLocation(rows)

        assertEquals(2, result.size)
    }

    @Test
    fun libraryRowsWithoutLocalPathRemainDistinct() {
        val rows = listOf(
            libraryRow("first", null, createdAtMillis = 2L),
            libraryRow("second", null, createdAtMillis = 1L)
        )

        assertEquals(2, PlexohDownloadsFolderScanner.deduplicateLibraryRowsByLocation(rows).size)
    }

    @Test
    fun hlsPlaylistDetectionAcceptsM3u8NameOrExtensionCaseInsensitively() {
        assertTrue(PlexohDownloadsFolderScanner.isHlsPlaylist("playlist.m3u8"))
        assertTrue(PlexohDownloadsFolderScanner.isHlsPlaylist("M3U8"))
        assertFalse(PlexohDownloadsFolderScanner.isHlsPlaylist("video.mp4"))
        assertFalse(PlexohDownloadsFolderScanner.isHlsPlaylist("playlist.m3u"))
        assertFalse(PlexohDownloadsFolderScanner.isHlsPlaylist("video.mp4.m3u8.tmp"))
    }

    @Test
    fun primaryExternalStoragePathHintBuildsPathForPlexohDownloads() {
        val result = PlexohDownloadsFolderScanner.buildPrimaryExternalStoragePathHint(
            volumeName = "external_primary",
            relativePath = "Download/Plexoh/",
            displayName = "song.mp3",
            subfolder = "Plexoh"
        )

        assertTrue(result != null)
        assertTrue(result!!.replace('\\\\', '/').endsWith("/Download/Plexoh/song.mp3"))
    }

    @Test
    fun primaryExternalStoragePathHintRejectsSecondaryVolumes() {
        assertEquals(
            null,
            PlexohDownloadsFolderScanner.buildPrimaryExternalStoragePathHint(
                volumeName = "ABCD-1234",
                relativePath = "Download/Plexoh/",
                displayName = "song.mp3",
                subfolder = "Plexoh"
            )
        )
    }

    @Test
    fun primaryExternalStoragePathHintRejectsPathsOutsidePlexohDownloads() {
        assertEquals(
            null,
            PlexohDownloadsFolderScanner.buildPrimaryExternalStoragePathHint(
                volumeName = "external_primary",
                relativePath = "Music/",
                displayName = "song.mp3",
                subfolder = "Plexoh"
            )
        )
    }

    @Test
    fun primaryExternalStoragePathHintRejectsTraversalAndPathSeparatorsInDisplayName() {
        listOf("../song.mp3", "nested/song.mp3", "nested\\\\song.mp3", ".", "..").forEach { name ->
            assertEquals(
                null,
                PlexohDownloadsFolderScanner.buildPrimaryExternalStoragePathHint(
                    volumeName = "external_primary",
                    relativePath = "Download/Plexoh/",
                    displayName = name,
                    subfolder = "Plexoh"
                )
            )
        }
    }

    @Test
    fun primaryExternalStoragePathHintKeepsDifferentSubfoldersDistinct() {
        val first = PlexohDownloadsFolderScanner.buildPrimaryExternalStoragePathHint(
            volumeName = "external_primary",
            relativePath = "Download/Plexoh/a/",
            displayName = "video.mp4",
            subfolder = "Plexoh"
        )
        val second = PlexohDownloadsFolderScanner.buildPrimaryExternalStoragePathHint(
            volumeName = "external_primary",
            relativePath = "Download/Plexoh/b/",
            displayName = "video.mp4",
            subfolder = "Plexoh"
        )

        assertTrue(first != null)
        assertTrue(second != null)
        assertFalse(first == second)
    }

}
