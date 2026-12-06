package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.model.PanelSettings

/** Update only the submitted form's baseline; other live drafts must not remount. */
internal fun PanelSettings.withSavedSection(fresh: PanelSettings, section: String): PanelSettings = PanelSettings(
    general = when (section) {
        "general" -> general.copy(defaultMethod = fresh.general.defaultMethod, onHoldTimeoutAction = fresh.general.onHoldTimeoutAction)
        "variables" -> general.copy(customVariables = fresh.general.customVariables)
        else -> general
    },
    subscription = if (section == "subscription") fresh.subscription else subscription,
    hwid = if (section == "hwid") fresh.hwid else hwid,
    notifications = if (section == "notifications") fresh.notifications else notifications,
    runtime = if (section == "runtime") fresh.runtime else runtime,
    cleanup = if (section == "cleanup") fresh.cleanup else cleanup,
    notificationEnable = if (section == "notificationEnable") fresh.notificationEnable else notificationEnable,
    telegramBot = if (section == "telegramBot") fresh.telegramBot else telegramBot,
    webhook = if (section == "webhook") fresh.webhook else webhook
)
