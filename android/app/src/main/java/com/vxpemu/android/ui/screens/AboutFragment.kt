package com.vxpemu.android.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.vxpemu.android.BuildConfig
import com.vxpemu.android.R
import com.vxpemu.android.emulator.NativeBridge

class AboutFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.fragment_about, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<TextView>(R.id.version_text).text = "Version ${BuildConfig.VERSION_NAME} · Android 9+"
        val core = try {
            NativeBridge.nativeCoreInfo()
        } catch (_: Throwable) {
            "VxpEmu libretro core"
        }
        view.findViewById<TextView>(R.id.core_info_text).text = "$core\nRGB565 · 30 FPS · save states · guest-file persistence"
        view.findViewById<com.google.android.material.button.MaterialButton>(R.id.project_page_button)
            .setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sawyer-dad/VxpEmudash")))
            }
    }
}
