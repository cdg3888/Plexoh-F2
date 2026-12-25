path = "/app/applet/app/src/main/java/com/cdgapp/plexoh/ui/navigation/PlexohNavigation.kt"
with open(path, "r") as f:
    lines = f.readlines()

new_block_1_2 = [
    "                                 onDownloadInstrumental = { track, format ->\n",
    "                                     val inputPath = track.directStreamUrl?.takeIf { it.isNotBlank() } ?: track.sourceUrl\n",
    "                                     val workRequest = androidx.work.OneTimeWorkRequestBuilder<com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker>()\n",
    "                                         .setInputData(\n",
    "                                             androidx.work.workDataOf(\n",
    "                                                 com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.KEY_INPUT_PATH to inputPath,\n",
    "                                                 com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.KEY_OUTPUT_TYPE to \"instrumental\",\n",
    "                                                 com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.KEY_FORMAT to format,\n",
    "                                                 com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.KEY_TITLE to track.title\n",
    "                                             )\n",
    "                                         )\n",
    "                                         .addTag(com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.TAG_KARAOKE_WORK)\n",
    "                                         .build()\n",
    "                                     val uniqueName = \"karaoke_job_${inputPath.hashCode()}_instrumental\"\n",
    "                                     androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(\n",
    "                                         uniqueName,\n",
    "                                         androidx.work.ExistingWorkPolicy.KEEP,\n",
    "                                         workRequest\n",
    "                                     )\n",
    "                                     scope.launch {\n",
    "                                         snackbarHostState.showSnackbar(\"Procesando Instrumental (${format.uppercase()}) en segundo plano...\")\n",
    "                                     }\n",
    "                                 },\n",
    "                                 onDownloadKaraokeVideo = { track ->\n",
    "                                     val inputPath = track.directStreamUrl?.takeIf { it.isNotBlank() } ?: track.sourceUrl\n",
    "                                     val workRequest = androidx.work.OneTimeWorkRequestBuilder<com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker>()\n",
    "                                         .setInputData(\n",
    "                                             androidx.work.workDataOf(\n",
    "                                                 com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.KEY_INPUT_PATH to inputPath,\n",
    "                                                 com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.KEY_OUTPUT_TYPE to \"karaoke_video\",\n",
    "                                                 com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.KEY_FORMAT to \"mp4\",\n",
    "                                                 com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.KEY_TITLE to track.title\n",
    "                                             )\n",
    "                                         )\n",
    "                                         .addTag(com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker.TAG_KARAOKE_WORK)\n",
    "                                         .build()\n",
    "                                     val uniqueName = \"karaoke_job_${inputPath.hashCode()}_karaoke_video\"\n",
    "                                     androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(\n",
    "                                         uniqueName,\n",
    "                                         androidx.work.ExistingWorkPolicy.KEEP,\n",
    "                                         workRequest\n",
    "                                     )\n",
    "                                     scope.launch {\n",
    "                                         snackbarHostState.showSnackbar(\"Procesando Video Karaoke en segundo plano...\")\n",
    "                                     }\n",
    "                                 }\n"
]

lines[642:683] = new_block_1_2

for idx in range(750, len(lines)):
    if "WorkManager.getInstance(context).enqueue(workRequest)" in lines[idx]:
        indent = lines[idx][:lines[idx].index("WorkManager")]
        new_local_enqueue = [
            f'{indent}val uniqueName = "karaoke_job_${{path.hashCode()}}_$selectedOutputType"\n',
            f'{indent}WorkManager.getInstance(context).enqueueUniqueWork(\n',
            f'{indent}    uniqueName,\n',
            f'{indent}    ExistingWorkPolicy.KEEP,\n',
            f'{indent}    workRequest\n',
            f'{indent})\n'
        ]
        lines[idx:idx+1] = new_local_enqueue
        break

with open(path, "w") as f:
    f.writelines(lines)
print("SUCCESS UPDATING PlexohNavigation.kt")
