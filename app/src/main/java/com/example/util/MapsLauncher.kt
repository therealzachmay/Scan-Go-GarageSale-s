package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object MapsLauncher {
    /**
     * Launches Google Maps turn-by-turn navigation immediately, falling back cleanly
     * to the universal HTTPS Maps directions URL if the Maps app isn't installed.
     */
    fun launchGpsDirections(
        context: Context,
        address: String,
        latitude: Double? = null,
        longitude: Double? = null
    ) {
        val destination = if (latitude != null && longitude != null) {
            "$latitude,$longitude"
        } else {
            address.trim()
        }
        if (destination.isBlank()) {
            Toast.makeText(context, "No street address provided for directions.", Toast.LENGTH_SHORT).show()
            return
        }

        val encoded = Uri.encode(destination)
        val navIntent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded")).apply {
            setPackage("com.google.android.apps.maps")
        }
        val webFallbackIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$encoded")
        )

        try {
            if (navIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(navIntent)
            } else {
                context.startActivity(webFallbackIntent)
            }
        } catch (_: Exception) {
            try {
                context.startActivity(webFallbackIntent)
            } catch (_: Exception) {
                Toast.makeText(context, "No map app found to start directions.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun shareSaleLink(context: Context, title: String, url: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Garage Sale: $title")
            putExtra(Intent.EXTRA_TEXT, "$title — Tap for details & instant GPS directions:\n$url")
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share Sale Link"))
    }

    fun openExternalUrl(context: Context, url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl))
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "No browser app found to open this link.", Toast.LENGTH_SHORT).show()
        }
    }
}
