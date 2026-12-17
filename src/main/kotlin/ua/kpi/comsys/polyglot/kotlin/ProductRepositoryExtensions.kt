package ua.kpi.comsys.polyglot.kotlin

import ua.kpi.comsys.polyglot.java.JavaProductRepository

/** Formats the store location of this repository as a printable header. */
fun JavaProductRepository.storeHeader(): String = "<< STORE: ${getStoreLocation()} >>"
