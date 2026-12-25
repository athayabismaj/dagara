package id.dagara.app.data.remote

import android.content.Context

@Suppress("UNUSED_PARAMETER")
internal fun createServerEndpoint(context: Context): ServerEndpoint = FixedServerEndpoint
