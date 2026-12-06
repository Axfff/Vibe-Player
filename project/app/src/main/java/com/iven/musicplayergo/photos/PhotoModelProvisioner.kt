package com.iven.musicplayergo.photos

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class PhotoModelProvisioner(private val context: Context) {
    private val bundled = context.assets.list("photo-models").orEmpty().toSet()
    fun needsNetwork(models: Map<PhotoModel, PhotoModelStatus>) = models.any { (model, status) -> status != PhotoModelStatus.READY && model.filename !in bundled }
    fun isMetered() = (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered

    suspend fun prepare(store: PhotoModelStore, download: ModelDownload,
        requiredModels: Collection<PhotoModel> = PhotoModel.values().toList(),
        progress: suspend (PhotoModel, Int) -> Unit) {
        val missing = store.inspect().filter { (model, status) -> model in requiredModels && status != PhotoModelStatus.READY }.keys
        for (model in missing) {
            withContext(Dispatchers.IO) {
                store.import(model, {
                    if (model.filename in bundled) context.assets.open("photo-models/${model.filename}")
                    else download.open(model.downloadUrl)
                }) { progress(model, it) }
                progress(model, 101) // Activation has completed, including hash verification.
            }
        }
    }
}
