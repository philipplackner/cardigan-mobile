package com.plcoding.cardiganapp.convention

import java.io.File

/** Returns the first executable file named [executable] in a directory of the `PATH`, or `null`. */
internal fun findOnPath(executable: String): File? =
    System
        .getenv("PATH")
        .orEmpty()
        .split(File.pathSeparator)
        .filter { it.isNotBlank() }
        .map { File(it, executable) }
        .firstOrNull { it.isFile && it.canExecute() }
