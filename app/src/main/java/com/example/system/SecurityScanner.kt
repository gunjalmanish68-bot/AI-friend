package com.example.system

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import com.example.data.local.ZyroPreferences
import com.example.data.model.ActiveThreat
import com.example.data.model.AllowlistRule
import java.util.Locale

class SecurityScanner(
    private val context: Context,
    private val prefs: ZyroPreferences
) {
    private val highRiskKeywords = listOf(
        "spyware", "keylogger", "stalkerware", "trojan", "malware", "adware", "ransom", "dropper"
    )

    private val officialInstallers = setOf(
        "com.android.vending",
        "com.google.android.feedback",
        "com.sec.android.app.samsungapps"
    )

    fun scanDevice(allowlistRules: List<AllowlistRule> = emptyList()): List<ActiveThreat> {
        val findings = mutableListOf<ActiveThreat>()
        val now = System.currentTimeMillis()
        val ignoredIds = prefs.getIgnoredThreatIds()
        val allowlistPatterns = (allowlistRules.map { it.pattern } + prefs.getAllowlistPatterns())
            .map { it.trim().lowercase(Locale.getDefault()) }
            .filter { it.isNotEmpty() }
            .distinct()

        inspectLaunchableApps(now, findings)
        inspectAccessibilityServices(now, findings)
        inspectDeviceAdministrators(now, findings)
        inspectDeviceLockAndAdb(now, findings)
        inspectProxyAndVpn(now, findings)
        inspectScamCalls(findings)

        return findings.distinctBy { it.id }.map { threat ->
            val allowlisted = allowlistPatterns.any { rule ->
                threat.target.lowercase(Locale.getDefault()).contains(rule) ||
                    threat.title.lowercase(Locale.getDefault()).contains(rule) ||
                    threat.category.lowercase(Locale.getDefault()).contains(rule) ||
                    threat.id.equals(rule, ignoreCase = true)
            }
            threat.copy(isIgnored = allowlisted || ignoredIds.contains(threat.id))
        }
    }

    private fun inspectLaunchableApps(now: Long, findings: MutableList<ActiveThreat>) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val activities = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())

        for (item in activities) {
            val pkg = item.activityInfo?.packageName ?: continue
            if (pkg == context.packageName) continue
            val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
            val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            if (isSystemApp) continue

            val appName = item.loadLabel(pm)?.toString().orEmpty()
            val text = "$pkg $appName".lowercase(Locale.getDefault())
            val kw = highRiskKeywords.firstOrNull { text.contains(it) }
            if (kw != null) {
                findings.add(
                    ActiveThreat(
                        id = "app_kw_$pkg",
                        title = "Suspicious App: $appName",
                        category = "SUSPICIOUS_APP",
                        severity = "CRITICAL",
                        target = pkg,
                        details = "App package \"$pkg\" contains flagged term \"$kw\".",
                        fixRoute = "APP_INFO",
                        detectedAtMillis = now
                    )
                )
                continue
            }

            val installer = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pm.getInstallSourceInfo(pkg).installingPackageName
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstallerPackageName(pkg)
                }
            }.getOrNull()

            val sideloaded = installer == null || installer !in officialInstallers
            if (sideloaded) {
                val perms = runCatching {
                    pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet().orEmpty()
                }.getOrDefault(emptySet())

                val sensitiveCount = listOf(
                    "android.permission.BIND_ACCESSIBILITY_SERVICE",
                    "android.permission.READ_SMS",
                    "android.permission.RECEIVE_SMS",
                    "android.permission.SYSTEM_ALERT_WINDOW",
                    "android.permission.RECORD_AUDIO"
                ).count { it in perms }

                if (sensitiveCount >= 2) {
                    findings.add(
                        ActiveThreat(
                            id = "app_sideload_$pkg",
                            title = "Sideloaded Risky App: $appName",
                            category = "SIDELOADED_APP",
                            severity = "HIGH",
                            target = pkg,
                            details = "Installed from ${installer ?: "sideloaded source"} with $sensitiveCount sensitive permissions.",
                            fixRoute = "APP_INFO",
                            detectedAtMillis = now
                        )
                    )
                }
            }
        }
    }

    private fun inspectAccessibilityServices(now: Long, findings: MutableList<ActiveThreat>) {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        if (raw.isBlank()) return

        val pm = context.packageManager
        raw.split(":").forEach { entry ->
            val cn = ComponentName.unflattenFromString(entry) ?: return@forEach
            val pkg = cn.packageName
            if (pkg == context.packageName) return@forEach
            val isSystem = runCatching {
                val info = pm.getApplicationInfo(pkg, 0)
                (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            }.getOrDefault(false)
            if (!isSystem) {
                findings.add(
                    ActiveThreat(
                        id = "a11y_$pkg",
                        title = "Third-Party Accessibility Service",
                        category = "ACCESSIBILITY",
                        severity = "HIGH",
                        target = pkg,
                        details = "${cn.shortClassName} in $pkg is enabled for accessibility access.",
                        fixRoute = "ACCESSIBILITY",
                        detectedAtMillis = now
                    )
                )
            }
        }
    }

    private fun inspectDeviceAdministrators(now: Long, findings: MutableList<ActiveThreat>) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return
        val admins = dpm.activeAdmins ?: return
        val pm = context.packageManager
        admins.forEach { admin ->
            val pkg = admin.packageName
            if (pkg == context.packageName) return@forEach
            val isSystem = runCatching {
                val info = pm.getApplicationInfo(pkg, 0)
                (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            }.getOrDefault(false)
            if (!isSystem) {
                findings.add(
                    ActiveThreat(
                        id = "admin_$pkg",
                        title = "Non-System Device Admin Active",
                        category = "DEVICE_ADMIN",
                        severity = "CRITICAL",
                        target = pkg,
                        details = "$pkg has active Device Administrator control.",
                        fixRoute = "DEVICE_ADMIN",
                        detectedAtMillis = now
                    )
                )
            }
        }
    }

    private fun inspectDeviceLockAndAdb(now: Long, findings: MutableList<ActiveThreat>) {
        val adbOn = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        }.getOrDefault(false)
        if (adbOn) {
            findings.add(
                ActiveThreat(
                    id = "sys_adb_enabled",
                    title = "USB Debugging (ADB) Enabled",
                    category = "ADB",
                    severity = "MEDIUM",
                    target = "adb_enabled",
                    details = "Developer USB Debugging is turned on. Disable it when not debugging.",
                    fixRoute = "DEVELOPER",
                    detectedAtMillis = now
                )
            )
        }

        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && !km.isDeviceSecure) {
            findings.add(
                ActiveThreat(
                    id = "sys_no_lockscreen",
                    title = "Lock Screen Not Secured",
                    category = "LOCKSCREEN",
                    severity = "HIGH",
                    target = "lockscreen_security",
                    details = "No PIN, pattern, or biometric lock is configured on this device.",
                    fixRoute = "SECURITY",
                    detectedAtMillis = now
                )
            )
        }
    }

    private fun inspectProxyAndVpn(now: Long, findings: MutableList<ActiveThreat>) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val proxyHost = cm?.defaultProxy?.host ?: System.getProperty("http.proxyHost")
        if (!proxyHost.isNullOrBlank()) {
            findings.add(
                ActiveThreat(
                    id = "net_http_proxy",
                    title = "Active HTTP Proxy Detected",
                    category = "NETWORK_PROXY",
                    severity = "HIGH",
                    target = proxyHost,
                    details = "HTTP traffic is routed through proxy host \"$proxyHost\".",
                    fixRoute = "SECURITY",
                    detectedAtMillis = now
                )
            )
        }

        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
            findings.add(
                ActiveThreat(
                    id = "net_active_vpn",
                    title = "VPN Traffic Tunnel Active",
                    category = "VPN",
                    severity = "MEDIUM",
                    target = "vpn_tunnel",
                    details = "Network traffic is passing through an active VPN tunnel.",
                    fixRoute = "SECURITY",
                    detectedAtMillis = now
                )
            )
        }
    }

    private fun inspectScamCalls(findings: MutableList<ActiveThreat>) {
        prefs.getScamCallAlerts().forEach { alert ->
            findings.add(
                ActiveThreat(
                    id = alert.id,
                    title = "Flagged Scam / High-Risk Call",
                    category = "SCAM_CALL",
                    severity = "HIGH",
                    target = alert.phoneNumber.ifBlank { "Unknown / Restricted" },
                    details = alert.reason,
                    fixRoute = "CALL_SCREEN",
                    detectedAtMillis = alert.timestampMillis
                )
            )
        }
    }
}
