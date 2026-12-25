package id.dagara.app.data.remote

import android.content.Context

internal fun createServerEndpoint(context: Context): ServerEndpoint = DevServerConfigStore(context)
