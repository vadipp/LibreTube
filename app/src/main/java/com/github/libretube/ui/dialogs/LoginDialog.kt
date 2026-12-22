package com.github.libretube.ui.dialogs

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.view.WindowManager
import androidx.core.app.ActivityCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.github.libretube.R
import com.github.libretube.api.AutheliaAuth
import com.github.libretube.api.RetrofitInstance
import com.github.libretube.constants.PreferenceKeys
import com.github.libretube.databinding.DialogLoginBinding
import com.github.libretube.helpers.BackendAddress
import com.github.libretube.helpers.PreferenceHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** One editable, encrypted backend account; saving authenticates both services. */
class LoginDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val binding = DialogLoginBinding.inflate(layoutInflater)
        val api = RetrofitInstance.pipedAuthUrl
        binding.backendDomain.setText(PreferenceHelper.getString("backend_domain", "").ifBlank {
            api.toHttpUrlOrNull()?.takeUnless { it.host == "pipedapi.kavin.rocks" || it.host == "unconfigured.invalid" }
                ?.newBuilder()?.encodedPath("/")?.build()?.toString()?.removePrefix("https://")?.trimEnd('/').orEmpty()
        })
        AutheliaAuth.session.credentialsFor(api)?.let { (username, password) ->
            binding.username.setText(username)
            binding.password.setText(password)
        }
        val result = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.backend_server)
            .setView(binding.root)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        result.setOnShowListener {
            result.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            result.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val address = try { BackendAddress(binding.backendDomain.text.toString()) }
                catch (e: IllegalArgumentException) {
                    binding.backendDomain.error = e.message
                    return@setOnClickListener
                }
                val username = binding.username.text.toString().trim()
                val password = binding.password.text.toString()
                if (username.isBlank() || password.isEmpty()) {
                    binding.password.error = getString(R.string.empty)
                    return@setOnClickListener
                }
                result.getButton(DialogInterface.BUTTON_POSITIVE).isEnabled = false
                result.getButton(DialogInterface.BUTTON_NEGATIVE).isEnabled = false
                isCancelable = false
                lifecycleScope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            AutheliaAuth.session.configure(address.api, address.portal, username, password)
                            PreferenceHelper.putString(PreferenceKeys.AUTH_INSTANCE, address.api)
                            PreferenceHelper.putString("backend_domain", address.domain)
                            PreferenceHelper.setUsername(username)
                            RetrofitInstance.apiLazyMgr.reset()
                        }
                        dismiss()
                        ActivityCompat.recreate(requireActivity())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        binding.password.error = getString(R.string.backend_save_failed)
                        result.getButton(DialogInterface.BUTTON_POSITIVE).isEnabled = true
                        result.getButton(DialogInterface.BUTTON_NEGATIVE).isEnabled = true
                        isCancelable = true
                    }
                }
            }
        }
        return result
    }
}
