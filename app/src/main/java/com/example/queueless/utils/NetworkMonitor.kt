package com.example.queueless.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.queueless.R
import com.google.android.material.snackbar.Snackbar

fun AppCompatActivity.observeNetworkConnection(
    rootView: View,
    anchorView: View? = null
) {
    val connectivityManager =
        getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    var offlineSnackbar: Snackbar? = null
    var wasDisconnected = false

    fun isCurrentlyConnected(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun showOfflineBanner() {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            wasDisconnected = true
            if (offlineSnackbar?.isShown == true) return@runOnUiThread

            offlineSnackbar = Snackbar.make(
                rootView,
                getString(R.string.err_network),
                Snackbar.LENGTH_INDEFINITE
            ).apply {
                anchorView?.let { setAnchorView(it) }
                setBackgroundTint(ContextCompat.getColor(this@observeNetworkConnection, R.color.error_red))
                setTextColor(ContextCompat.getColor(this@observeNetworkConnection, R.color.text_white))
                setActionTextColor(ContextCompat.getColor(this@observeNetworkConnection, R.color.text_white))
                setAction(getString(R.string.btn_dismiss)) { dismiss() }
                show()
            }
        }
    }

    fun hideOfflineBanner() {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            offlineSnackbar?.dismiss()
            offlineSnackbar = null

            if (wasDisconnected) {
                wasDisconnected = false
                Snackbar.make(
                    rootView,
                    getString(R.string.msg_network_restored),
                    Snackbar.LENGTH_SHORT
                ).apply {
                    anchorView?.let { setAnchorView(it) }
                    setBackgroundTint(
                        ContextCompat.getColor(
                            this@observeNetworkConnection,
                            R.color.secondary_teal
                        )
                    )
                    setTextColor(
                        ContextCompat.getColor(
                            this@observeNetworkConnection,
                            R.color.text_white
                        )
                    )
                    show()
                }
            }
        }
    }

    val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            hideOfflineBanner()
        }

        override fun onLost(network: Network) {
            if (!isCurrentlyConnected()) {
                showOfflineBanner()
            }
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            val hasInternet =
                networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (hasInternet) {
                hideOfflineBanner()
            } else {
                showOfflineBanner()
            }
        }
    }

    lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            if (!isCurrentlyConnected()) {
                showOfflineBanner()
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, networkCallback)
        }

        override fun onStop(owner: LifecycleOwner) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback)
            } catch (_: IllegalArgumentException) {
                // Abaikan jika callback sudah dilepas
            }
        }
    })
}