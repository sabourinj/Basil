package com.basil.grocyscanner.data.repository

import com.basil.grocyscanner.data.local.UnknownBarcodeLookup

/** What the Scan screen needs to handle a barcode Grocy doesn't know. */
interface UnknownProductLookup {
    /** Which lookup Settings asks for. */
    suspend fun unknownBarcodeLookup(): UnknownBarcodeLookup

    /**
     * Looks [barcode] up in Basil's own sources and, when one names it, creates the
     * product in Grocy with that barcode (and no stock). Null when nothing was created.
     */
    suspend fun createProductFromBasilLookup(barcode: String): BasilLookupProduct?
}

/** A product Basil's lookup just created; [imageUrl] is the source's picture, if it had one. */
data class BasilLookupProduct(val imageUrl: String?)
