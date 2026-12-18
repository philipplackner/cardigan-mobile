package com.plcoding.cardiganapp.core.data.session

import java.io.File

internal actual fun SessionFolder.deleteContents() {
    val entries = checkNotNull(File(path).listFiles()) { "The session folder can't be read" }
    val remaining = entries.filterNot { it.deleteRecursively() }
    check(remaining.isEmpty()) { "${remaining.size} session files couldn't be deleted" }
}
