package com.cdgapp.plexoh.data.engines.ytdlp

import java.io.File
import java.io.IOException

/**
 * Installs a downloaded yt-dlp binary without ever copying over the only known-good
 * executable. A deterministic backup also allows recovery if the process dies between
 * the two renames.
 */
internal object YtDlpBinaryInstaller {
    private const val MIN_BINARY_BYTES = 1_000_000L
    private const val BACKUP_NAME = "yt-dlp.install-backup"

    fun recoverInterruptedInstall(target: File) {
        val backup = File(target.parentFile, BACKUP_NAME)
        val temp = File(target.parentFile, "yt-dlp.download.tmp")
        when {
            !isValidBinary(target) && isValidBinary(backup) -> {
                if (target.exists() && !target.delete()) {
                    throw IOException("No se pudo retirar el binario yt-dlp inválido.")
                }
                if (!backup.renameTo(target)) {
                    throw IOException("No se pudo restaurar la copia de seguridad de yt-dlp.")
                }
                if (!target.setExecutable(true, false)) {
                    throw IOException("No se pudieron restaurar los permisos de ejecución de yt-dlp.")
                }
            }
            isValidBinary(target) -> {
                if (backup.exists() && !backup.delete()) {
                    // A valid target is usable; leave backup for a later cleanup attempt.
                }
            }
            !target.exists() && backup.exists() -> {
                if (!backup.renameTo(target)) {
                    throw IOException("No se pudo recuperar el binario anterior de yt-dlp.")
                }
                if (!target.setExecutable(true, false)) {
                    throw IOException("No se pudieron restaurar los permisos de ejecución de yt-dlp.")
                }
            }
        }
        if (temp.exists()) temp.delete()
    }

    fun installValidatedBinary(temp: File, target: File) {
        if (!isValidBinary(temp)) throw IOException("El binario temporal de yt-dlp no es válido.")
        val parent = target.parentFile
            ?: throw IOException("No se pudo determinar el directorio de yt-dlp.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("No se pudo crear el directorio de yt-dlp.")
        }
        val backup = File(parent, BACKUP_NAME)
        if (backup.exists()) {
            if (isValidBinary(target)) {
                if (!backup.delete()) {
                    throw IOException("No se pudo limpiar la copia de seguridad anterior de yt-dlp.")
                }
            } else {
                if (target.exists() && !target.delete()) {
                    throw IOException("No se pudo retirar el binario yt-dlp inválido.")
                }
                if (!backup.renameTo(target)) {
                    throw IOException("No se pudo recuperar la copia de seguridad anterior de yt-dlp.")
                }
                if (!target.setExecutable(true, false)) {
                    throw IOException("No se pudieron restaurar los permisos del binario anterior de yt-dlp.")
                }
                throw IOException("Se recuperó el binario anterior; vuelva a intentar la actualización.")
            }
        }
        if (!temp.setExecutable(true, false)) {
            throw IOException("No se pudieron establecer permisos de ejecución para yt-dlp.")
        }

        val hadTarget = target.exists()
        if (hadTarget && !target.renameTo(backup)) {
            throw IOException("No se pudo respaldar el binario actual de yt-dlp; no se reemplazó.")
        }
        try {
            if (!temp.renameTo(target)) {
                throw IOException("No se pudo instalar el nuevo binario de yt-dlp.")
            }
            if (!isValidBinary(target) || !target.canExecute()) {
                throw IOException("El binario instalado de yt-dlp no superó la validación.")
            }
            if (backup.exists() && !backup.delete()) {
                // Keep the known-good backup if the filesystem refuses cleanup.
            }
        } catch (error: Exception) {
            if (target.exists() && (!isValidBinary(target) || !target.canExecute())) {
                target.delete()
            }
            if (hadTarget && backup.exists() && !target.exists() && !backup.renameTo(target)) {
                throw IOException("Falló la instalación de yt-dlp y no se pudo restaurar el binario anterior.", error)
            }
            throw error
        }
    }

    internal fun isValidBinary(file: File): Boolean {
        if (!file.isFile || file.length() < MIN_BINARY_BYTES) return false
        return file.inputStream().use { input ->
            val header = ByteArray(2)
            input.read(header) == 2 &&
                ((header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) ||
                    (header[0] == '#'.code.toByte() && header[1] == '!'.code.toByte()))
        }
    }
}
