package com.lumora.wallpapers.data.model

/**
 * A collection defined by a document in the Firestore `collections` collection.
 * The document ID is the [slug]; wallpapers join it by listing that slug in their `collections` array.
 */
data class CollectionInfo(
    val slug: String,
    val title: String,
    val description: String = "",
    /** Optional search word. When set, Wallhaven and Pixabay results for it are mixed into the collection. */
    val query: String? = null,
    /**
     * Optional Pixabay category token (nature, animals, science...). When set, Pixabay and Wallhaven
     * wallpapers of that category are mixed into the collection, like the old category chips.
     */
    val category: String? = null,
    val featured: Boolean = false,
    val order: Long = 0,
)