package com.plcoding.cardiganapp.core.data.session

/** The folder that holds only the session store's files. It is kept out of device backups. */
internal class SessionFolder(
    val path: String,
)

/** Deletes everything in the folder, but not the folder itself. Throws when something is left. */
internal expect fun SessionFolder.deleteContents()
