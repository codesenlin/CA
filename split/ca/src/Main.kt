package ca.kotlin.splitca

import ca.kotlin.ca.installCA
import ca.kotlin.core.installGlobalUtils
import ca.kotlin.core.installInternal

fun main() {
    installInternal()
    installGlobalUtils()
    installCA()
}
