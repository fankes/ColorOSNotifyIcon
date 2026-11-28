/*
 * ColorOSNotifyIcon - Optimize notification icons for ColorOS and adapt to native notification icon specifications.
 * Copyright (C) 2017 Fankes Studio(qzmmcn@163.com)
 * https://github.com/fankes/ColorOSNotifyIcon
 *
 * This software is non-free but opensource software: you can redistribute it
 * and/or modify it under the terms of the GNU Affero General Public License
 * as published by the Free Software Foundation; either
 * version 3 of the License, or any later version.
 * <p>
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * and eula along with this software.  If not, see
 * <https://www.gnu.org/licenses/>
 *
 * This file is created by fankes on 2022/3/25.
 */
@file:Suppress("ConstPropertyName")

package com.fankes.coloros.notify.hook.entity

import android.annotation.SuppressLint
import android.app.Notification
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.content.getSystemService
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.children
import androidx.core.view.setPadding
import com.fankes.coloros.notify.R
import com.fankes.coloros.notify.const.PackageName
import com.fankes.coloros.notify.data.ConfigData
import com.fankes.coloros.notify.service.IconRuleUpdateService
import com.fankes.coloros.notify.utils.factory.appLastUpdateTimeOf
import com.fankes.coloros.notify.utils.factory.appNameOf
import com.fankes.coloros.notify.utils.factory.colorAlphaOf
import com.fankes.coloros.notify.utils.factory.delayedRun
import com.fankes.coloros.notify.utils.factory.isSystemInDarkMode
import com.fankes.coloros.notify.utils.factory.isUpperOfColorOS17
import com.fankes.coloros.notify.utils.factory.launcherActivitiesOf
import com.fankes.coloros.notify.utils.factory.launcherIconOf
import com.fankes.coloros.notify.utils.factory.runInSafe
import com.fankes.coloros.notify.utils.factory.safeOf
import com.fankes.coloros.notify.utils.factory.safeOfFalse
import com.fankes.coloros.notify.utils.factory.safeOfNull
import com.fankes.coloros.notify.utils.factory.stampToDate
import com.fankes.coloros.notify.utils.tool.ActivationPromptTool
import com.fankes.coloros.notify.utils.tool.IconAdaptationTool
import com.fankes.coloros.notify.utils.tool.IconRuleManagerTool
import com.fankes.coloros.notify.utils.tool.NotificationIconTool
import com.fankes.coloros.notify.utils.tool.SystemUITool
import com.fankes.coloros.notify.wrapper.BuildConfigWrapper
import com.highcapable.anip.sdk.Anip
import com.highcapable.betterandroid.system.extension.component.getParcelableCompat
import com.highcapable.betterandroid.system.extension.utils.AndroidVersion
import com.highcapable.betterandroid.ui.extension.component.base.getDrawableCompat
import com.highcapable.betterandroid.ui.extension.component.base.toPx
import com.highcapable.betterandroid.ui.extension.view.outlineProvider
import com.highcapable.kavaref.KavaRef.Companion.asResolver
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.kavaref.condition.type.VagueType
import com.highcapable.kavaref.extension.VariousClass
import com.highcapable.kavaref.extension.classOf
import com.highcapable.kavaref.extension.toClass
import com.highcapable.kavaref.extension.toClassOrNull
import com.highcapable.yukihookapi.YukiHook
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.highcapable.yukihookapi.extension.kavaref.hookAll
import com.highcapable.yukihookapi.extension.kavaref.lazyClassOrNull
import com.highcapable.yukihookapi.hook.entity.YukiBaseHooker
import com.highcapable.yukihookapi.hook.log.YLog
import com.highcapable.yukihookapi.runtime.YukiHookRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.WeakHashMap
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.milliseconds

/**
 * 系统界面核心 Hook 类
 */
object SystemUIHooker : YukiBaseHooker() {

    /** 私有定时执行记录 */
    private const val LAST_AUTO_UPDATE_DATE = "${BuildConfigWrapper.APPLICATION_ID}.last_auto_update_date"

    /** 原生存在的类 */
    private val ContrastColorUtilClass by lazyClassOrNull("com.android.internal.util.ContrastColorUtil")

    /** 原生存在的类 */
    private val NotificationUtilsClass by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.notification.NotificationUtils")

    /** 原生存在的类 */
    private val NotificationIconAreaControllerClass by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.phone.NotificationIconAreaController")

    /** 原生存在的类 */
    private val NotificationEntryClass by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.notification.collection.NotificationEntry")

    /** 原生存在的类 */
    private val StatusBarIconClass by lazyClassOrNull("com.android.internal.statusbar.StatusBarIcon")

    /** 原生存在的类 */
    private val StatusBarIconViewClass by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.StatusBarIconView")

    /** 原生存在的类 */
    private val IconBuilderClass by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.notification.icon.IconBuilder")

    /** 原生存在的类 */
    private val IconManagerClass by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.notification.icon.IconManager")

    /** 原生存在的类 */
    private val NotificationBackgroundViewClass by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.notification.row.NotificationBackgroundView")

    /** 原生存在的类 */
    private val PlayerViewHolderClass by lazyClassOrNull("${PackageName.SYSTEMUI}.media.PlayerViewHolder")

    /** 原生存在的类 */
    private val MediaDataClass by lazyClassOrNull("${PackageName.SYSTEMUI}.media.MediaData")

    /** 原生存在的类 */
    private val ViewConfigCoordinatorClass by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.notification.collection.coordinator.ViewConfigCoordinator")

    /** 原生存在的类 - 旧版本不存在 */
    private val LegacyNotificationIconAreaControllerImpl by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.phone.LegacyNotificationIconAreaControllerImpl")

    /** ColorOS 存在的类 - 旧版本不存在 */
    private val OplusContrastColorUtilClass by lazyClassOrNull("com.oplusos.util.OplusContrastColorUtil")

    /** ColorOS 存在的类 - 旧版本不存在 */
    private val OplusNotificationBackgroundViewClass by lazyClassOrNull("com.oplusos.systemui.statusbar.notification.row.OplusNotificationBackgroundView")

    /** ColorOS 存在的类 - 旧版本不存在 */
    private val OplusMediaControlPanelClass by lazyClassOrNull("com.oplusos.systemui.media.OplusMediaControlPanel")

    /** ColorOS 存在的类 - 旧版本不存在 */
    private val OplusMediaViewControllerClass by lazyClassOrNull("com.oplusos.systemui.media.OplusMediaViewController")

    /** ColorOS 存在的类 - 旧版本不存在 */
    private val BasePlayViewHolderClass by lazyClassOrNull("com.oplusos.systemui.media.base.BasePlayViewHolder")

    /** ColorOS 存在的类 - 旧版本不存在 */
    private val OplusNotificationSmallIconUtilClass by lazyClassOrNull("com.oplus.systemui.statusbar.notification.util.OplusNotificationSmallIconUtil")

    /** ColorOS 存在的类 - 旧版本不存在 */
    private val OplusNotificationHeaderViewWrapperExImpClass by lazyClassOrNull("com.oplus.systemui.statusbar.notification.row.wrapper.OplusNotificationHeaderViewWrapperExImp")

    /** ColorOS 16 的折叠通知组包装器，17 已移除此类 */
    private val OplusNotificationGroupTemplateWrapperClass by lazyClassOrNull("com.oplus.systemui.notification.row.oplusgroup.OplusNotificationGroupTemplateWrapper")

    /** ColorOS 存在的类 - 旧版本不存在 */
    private val GroupIconManagerClass by lazyClassOrNull("com.oplus.systemui.notification.row.oplusgroup.GroupIconManager")

    /** ColorOS 存在的类 - 旧版本不存在 */
    private val OplusNotificationGroupExtImplClass by lazyClassOrNull("com.oplus.systemui.notification.row.oplusgroup.OplusNotificationGroupExtImpl")

    /** 根据多个版本存在不同的包名相同的类 */
    private val OplusNotificationIconAreaControllerClass by lazyClassOrNull(
        VariousClass(
            "com.oplus.systemui.statusbar.phone.OplusNotificationIconAreaController",
            "com.oplusos.systemui.statusbar.phone.OplusNotificationIconAreaController",
            "com.oplusos.systemui.statusbar.policy.OplusNotificationIconAreaController",
            "com.coloros.systemui.statusbar.policy.ColorNotificationIconAreaController"
        )
    )

    /** 根据多个版本存在不同的包名相同的类 */
    private val SystemPromptControllerClass by lazyClassOrNull(
        VariousClass(
            "com.oplus.systemui.statusbar.controller.SystemPromptController",
            "com.oplusos.systemui.statusbar.policy.SystemPromptController",
            "com.coloros.systemui.statusbar.policy.ColorSystemPromptController"
        )
    )

    /** 根据多个版本存在不同的包名相同的类 */
    private val RoundRectDrawableUtilClass by lazyClassOrNull(
        VariousClass(
            "com.oplusos.systemui.notification.util.RoundRectDrawableUtil",
            "com.coloros.systemui.notification.util.RoundRectDrawableUtil"
        )
    )

    /** 根据多个版本存在不同的包名相同的类 */
    private val RoundRectDrawableUtil_CompanionClass by lazyClassOrNull(
        VariousClass(
            $$"com.oplusos.systemui.notification.util.RoundRectDrawableUtil$Companion",
            $$"com.coloros.systemui.notification.util.RoundRectDrawableUtil$Companion"
        )
    )

    /** 根据多个版本存在不同的包名相同的类 */
    private val DndAlertHelperClass by lazyClassOrNull(
        VariousClass(
            "com.oplus.systemui.statusbar.notification.helper.DndAlertHelper",
            "com.oplusos.systemui.notification.helper.DndAlertHelper",
            "com.coloros.systemui.notification.helper.DndAlertHelper"
        )
    )

    /** 根据多个版本存在不同的包名相同的类 */
    private val OplusPowerNotificationWarningsClass by lazyClassOrNull(
        VariousClass(
            "com.oplus.systemui.statusbar.notification.power.OplusPowerNotificationWarnings",
            "com.oplusos.systemui.notification.power.OplusPowerNotificationWarnings",
            "com.coloros.systemui.notification.power.ColorosPowerNotificationWarnings"
        )
    )

    /** 根据多个版本存在不同的包名相同的类 */
    private val StatusBarNotificationPresenterClass by lazyClassOrNull(
        VariousClass(
            "${PackageName.SYSTEMUI}.statusbar.phone.StatusBarNotificationPresenter",
            "${PackageName.SYSTEMUI}.statusbar.phone.StatusBar"
        )
    )

    /** 根据多个版本存在不同的包名相同的类 */
    private val ExpandableNotificationRowClass by lazyClassOrNull(
        VariousClass(
            "${PackageName.SYSTEMUI}.statusbar.notification.row.ExpandableNotificationRow",
            "${PackageName.SYSTEMUI}.statusbar.ExpandableNotificationRow"
        )
    )

    /** 根据多个版本存在不同的包名相同的类 */
    private val NotificationViewWrapperClass by lazyClassOrNull(
        VariousClass(
            "${PackageName.SYSTEMUI}.statusbar.notification.row.wrapper.NotificationViewWrapper",
            "${PackageName.SYSTEMUI}.statusbar.notification.NotificationViewWrapper"
        )
    )

    /** 根据多个版本存在不同的包名相同的类 */
    private val NotificationHeaderViewWrapperClass by lazyClassOrNull(
        VariousClass(
            "${PackageName.SYSTEMUI}.statusbar.notification.row.wrapper.NotificationHeaderViewWrapper",
            "${PackageName.SYSTEMUI}.statusbar.notification.NotificationHeaderViewWrapper"
        )
    )

    /** ColorOS 16+ 存在的类 - 会话通知模板包装器 */
    private val NotificationConversationTemplateViewWrapperClass by lazyClassOrNull(
        "${PackageName.SYSTEMUI}.statusbar.notification.row.wrapper.NotificationConversationTemplateViewWrapper"
    )

    /** ColorOS 16+ 存在的类 - 息屏时钟的通知图标布局 */
    private val AodNotificationLayoutClass by lazyClassOrNull("com.oplus.systemui.aod.aodclock.off.notification.NotificationLayout")

    /** ColorOS 16+ 存在的类 - 息屏插件 */
    private val AodPluginCallImplClass by lazyClassOrNull("com.oplus.systemui.aod.plugin.AodPluginCallImpl")

    /** ColorOS 16+ 存在的类 - 锁屏通知分发器 */
    private val LockScreenNotificationDispatcherClass by lazyClassOrNull("com.android.systemui.statusbar.LockScreenNotificationDispatcher")

    /** ColorOS 16+ 存在的类 - 系统依赖注入入口 */
    private val DependencyExClass by lazyClassOrNull("com.android.systemui.DependencyEx")

    /** ColorOS 16+ 存在的类 - 全屏应用通知轻反馈 */
    private val FullScreenBannerHelperClass by lazyClassOrNull("com.oplus.systemui.notification.interruption.fullscreenbanner.FullScreenBannerHelper")

    /** ColorOS 16+ 存在的类 - 需要合成头像与应用图标角标的应用名单 */
    private val NotificationIconBadgePackagesClass by lazyClassOrNull("com.oplus.systemui.notification.NotificationIconBadgePackages")

    /** ColorOS 16+ 存在的类 - 头像与应用图标角标的合成图标 */
    private val DrawableWithBadgeClass by lazyClassOrNull("com.oplus.systemui.notification.utlils.DrawableWithBadge")

    /** ColorOS 16+ 存在的类 - 锁屏岛 (锁屏胶囊) 图标数据 */
    private val CapsuleNotificationIconDataClass by lazyClassOrNull(
        $$"com.oplus.systemui.notification.lockscreen.notification.CapsuleNotificationDataController$NotificationIconData"
    )

    /** 原生存在的类 - 当前媒体面板及其数据由系统统一保存 */
    private val MediaPlayerDataClass by lazyClassOrNull("${PackageName.SYSTEMUI}.media.controls.ui.controller.MediaPlayerData")

    /** ColorOS 17+ 存在的类 - 通知媒体面板在主线程写入封面与应用图标 */
    private val MediaPanelIconBinderClass by lazyClassOrNull($$"com.oplus.systemui.media.controls.ui.MediaControlPanelExtImp$proxyBindArtworkAndColors$1$1$2")

    /** ColorOS 16 存在的类 - 通知媒体面板在主线程写入封面与应用图标 */
    private val LegacyMediaPanelIconBinderClass by lazyClassOrNull($$"com.oplus.systemui.media.controls.ui.MediaControlPanelExtImp$proxyBindArtworkAndColors$1$1$1")

    /** ColorOS 16+ 控制中心独立播放器的图标加载入口 */
    private val QsMediaViewHolderClass by lazyClassOrNull($$"com.oplus.systemui.qs.media.OplusMediaViewPagerAdapter$OplusMediaViewHolder")

    /** ColorOS 16+ 控制中心独立播放器面板 */
    private val QsMediaDetailPanelClass by lazyClassOrNull("com.oplus.systemui.qs.media.OplusQsMediaDetailPanelDialog")

    /** 原生窗口管理器，用于读取当前显示的控制中心媒体面板 */
    private val WindowManagerGlobalClass by lazyClassOrNull("android.view.WindowManagerGlobal")

    /** ColorOS 存在的类 - 流体云插件连接入口 */
    private val SeedlingPluginManagerClass by lazyClassOrNull("com.oplus.systemui.statusbar.seeding.SeedlingPluginManager")

    /** ColorOS 存在的类 - 媒体流体云图标文件工具 */
    private val MediaFileUtilClass by lazyClassOrNull("com.oplus.systemui.media.seedling.utils.FileUtil")

    /** ColorOS 存在的类 - 媒体流体云客户端的公共实现 */
    private val AbsMediaClientClass by lazyClassOrNull("com.oplus.systemui.media.seedling.client.AbsMediaClient")

    /** ColorOS 存在的类 - Spotify 媒体流体云应用图标加载器 */
    private val SpotifyAppIconLoaderClass by lazyClassOrNull("com.oplus.systemui.media.seedling.client.browser.spotify.SpotifyAppIconLoader")

    /** 原生存在的类 - 锁屏岛收起状态和息屏共用的通知图标数据 */
    private val LockScreenNotificationIconDataClass by lazyClassOrNull("${PackageName.SYSTEMUI}.util.LockScreenNotificationIconData")

    /** 原生存在的类 - 依赖容器，媒体数据管理器以 Lazy 字段保存在其中 */
    private val DependencyClass by lazyClassOrNull("${PackageName.SYSTEMUI}.Dependency")

    /** 原生存在的类 - 通知面板布局控制器，持有面板实际使用的配置分发器 */
    private val NotificationStackScrollLayoutControllerClass by lazyClassOrNull("${PackageName.SYSTEMUI}.statusbar.notification.stack.NotificationStackScrollLayoutController")

    /** ColorOS 进程应用新系统配置时的通用注入类 */
    private val OplusCommonInjectorClass by lazyClassOrNull("oplus.android.OplusCommonInjector")

    /** 根据多个版本存在不同的方法相同的类 */
    private val StatusBarIconControllerClass by lazyClassOrNull(
        VariousClass(
            "${PackageName.SYSTEMUI}.statusbar.StatusBarIconView",
            "com.oplus.systemui.statusbar.phone.StatusBarIconControllerExImpl"
        )
    )

    private val notificationChildrenContainerClass by lazyClassOrNull(
        VariousClass(
            "${PackageName.SYSTEMUI}.statusbar.notification.stack.NotificationChildrenContainer",
            "${PackageName.SYSTEMUI}.statusbar.NotificationChildrenContainer"
        )
    )

    private val notificationMediaManagerClass by lazyClassOrNull(
        VariousClass(
            "${PackageName.SYSTEMUI}.statusbar.NotificationMediaManager",
            "${PackageName.SYSTEMUI}.media.NotificationMediaManager"
        )
    )

    private val notificationEntrySbnMethod by lazy {
        NotificationEntryClass?.resolve()?.optional()?.firstMethodOrNull {
            name = "getSbn"
        }
    }
    private val notificationRowEntryMethod by lazy {
        ExpandableNotificationRowClass?.resolve()?.optional()?.firstMethodOrNull {
            name = "getEntry"
        }
    }
    private val notificationWrapperRowField by lazy {
        NotificationViewWrapperClass?.resolve()?.optional()?.firstFieldOrNull {
            name = "mRow"
        }
    }
    private val notificationWrapperIconField by lazy {
        NotificationHeaderViewWrapperClass?.resolve()?.optional()?.firstFieldOrNull {
            name = "mIcon"
        }
    }
    private val conversationBadgeBackgroundField by lazy {
        NotificationConversationTemplateViewWrapperClass?.resolve()?.optional(silent = true)?.firstFieldOrNull { name = "conversationBadgeBg" }
    }
    private val rowChildrenContainerField by lazy {
        ExpandableNotificationRowClass?.resolve()?.optional()?.firstFieldOrNull {
            name = "mChildrenContainer"
        }
    }
    private val rowChildrenContainerMethod by lazy {
        ExpandableNotificationRowClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getChildrenContainer"
            emptyParameters()
        }
    }
    private val rowParentMethod by lazy {
        ExpandableNotificationRowClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getNotificationParent"
            emptyParameters()
        }
    }
    private val statusIconNotificationField by lazy {
        StatusBarIconViewClass?.resolve()?.optional()?.firstFieldOrNull {
            name = "mNotification"
        }
    }
    private val iconManagerBuilderField by lazy {
        IconManagerClass?.resolve()?.optional()?.firstFieldOrNull {
            name = "iconBuilder"
        }
    }
    private val iconBuilderContextField by lazy {
        IconBuilderClass?.resolve()?.optional()?.firstFieldOrNull {
            name = "context"
        }
    }
    private val statusBarIconField by lazy {
        StatusBarIconClass?.resolve()?.optional()?.firstFieldOrNull {
            name = "icon"
            type = Icon::class
        }
    }
    private val iconManagerUpdateIconsMethod by lazy {
        IconManagerClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "updateIcons"
            parameters { it.size == 2 && it[0] == NotificationEntryClass && it[1] == classOf<Boolean>() }
        }
    }
    private val iconManagerCollectionField by lazy {
        IconManagerClass?.resolve()?.optional(silent = true)?.firstFieldOrNull {
            name = "notifCollection"
        }
    }
    private val iconSameAsMethod by lazy {
        Icon::class.resolve().optional(silent = true).firstMethodOrNull {
            name = "sameAs"
            parameters(Icon::class)
        }
    }
    private val mediaClientInitializedField by lazy {
        AbsMediaClientClass?.resolve()?.optional(silent = true)?.firstFieldOrNull {
            name = "isFirstInit"
        }
    }
    private val mediaClientLoadedMethod by lazy {
        AbsMediaClientClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "onMediaDataLoaded"
            parameterCount = 1
        }
    }
    private val groupIconField by lazy {
        OplusNotificationGroupExtImplClass?.resolve()?.optional(silent = true)?.firstFieldOrNull {
            name = "oplusIcon"
        }
    }
    private val headerBaseMethod by lazy {
        OplusNotificationHeaderViewWrapperExImpClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getBase"
            superclass()
        }
    }
    private val headerRightIconField by lazy {
        OplusNotificationHeaderViewWrapperExImpClass?.resolve()?.optional(silent = true)?.firstFieldOrNull {
            name = "mRightIcon"
        }
    }
    private val headerHideBadgeMethod by lazy {
        OplusNotificationHeaderViewWrapperExImpClass?.resolve()?.optional()?.firstMethodOrNull {
            name = "hideRightIconForBadge"
            emptyParameters()
            superclass()
        }
    }
    private val badgePackagesInstanceMethod by lazy {
        NotificationIconBadgePackagesClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getInstance"
        }
    }
    private val badgePackagesContainsMethod by lazy {
        NotificationIconBadgePackagesClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "contains"
        }
    }
    private val badgeDrawableSetBadgeMethod by lazy {
        DrawableWithBadgeClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "setBadge"
            parameterCount = 2
        }
    }
    private val dependencyInstanceField by lazy {
        DependencyClass?.resolve()?.optional(silent = true)?.firstFieldOrNull { name = "sDependency" }
    }
    private val dependencyMediaManagerField by lazy {
        DependencyClass?.resolve()?.optional(silent = true)?.firstFieldOrNull { name = "mNotificationMediaManager" }
    }
    private val lazyMediaManagerGetMethod by lazy {
        dependencyMediaManagerField?.self?.type?.toClass()?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "get"
            emptyParameters()
        }
    }
    private val mediaManagerPipelineField by lazy {
        notificationMediaManagerClass?.resolve()?.optional(silent = true)?.firstFieldOrNull { name = "mNotifPipeline" }
    }
    private val pipelineNotificationsMethod by lazy {
        mediaManagerPipelineField?.self?.type?.toClass()?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getAllNotifs"
            emptyParameters()
        }
    }
    private val collectionNotificationsMethod by lazy {
        iconManagerCollectionField?.self?.type?.toClass()?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getAllNotifs"
            emptyParameters()
        }
    }
    private val groupContainingRowMethod by lazy {
        notificationChildrenContainerClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getContainingNotification"
            emptyParameters()
        }
    }
    private val groupHeaderMethod by lazy {
        notificationChildrenContainerClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getNotificationHeaderWrapper"
            emptyParameters()
        }
    }
    private val groupExtMethod by lazy {
        notificationChildrenContainerClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getExt"
            emptyParameters()
        }
    }
    private val groupCurrentHeaderField by lazy {
        notificationChildrenContainerClass?.resolve()?.optional()?.firstFieldOrNull {
            name = "mCurrentHeader"
            superclass()
        }
    }
    private val statusIconRadiusField by lazy {
        StatusBarIconViewClass?.resolve()?.optional(silent = true)?.firstFieldOrNull { name = "sIconRadiusFraction" }
            ?: StatusBarIconControllerClass?.resolve()?.optional(silent = true)?.firstFieldOrNull { name = "sIconRadiusFraction" }
    }
    private val statusIconSizeField by lazy {
        StatusBarIconViewClass?.resolve()?.optional(silent = true)?.firstFieldOrNull { name = "sNotificationRoundIconSize" }
            ?: StatusBarIconControllerClass?.resolve()?.optional(silent = true)?.firstFieldOrNull { name = "sNotificationRoundIconSize" }
    }
    private val roundIconMethod by lazy {
        RoundRectDrawableUtil_CompanionClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "getRoundRectDrawable"
            parameters(Drawable::class, Float::class, Int::class, Int::class, Context::class)
        }
    }
    private val roundIconCompanionField by lazy {
        RoundRectDrawableUtilClass?.resolve()?.optional()?.firstFieldOrNull { name = "Companion" }
    }

    /** SystemUI 进程上下文 */
    @Suppress("StaticFieldLeak")
    private var globalContext: Context? = null

    /** 媒体图标在后台加载，通知集合只允许主线程访问；随通知实体更新并用弱引用保存原始通知 */
    private val appIconNotifications = WeakHashMap<Any, StatusBarNotification>()

    /** 插件重连时不重复安装同一个通知入口的 Hook */
    private val seedlingIconHandlers = HashSet<Class<*>>()

    /** SystemUI 进程内用于恢复和更新 ANIP 快照的协程作用域 */
    private val iconRuleScopeDelegate = lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private val iconRuleScope by iconRuleScopeDelegate

    /** 当前运行时是否提供模块共享文件，不提供时回退为 SystemUI 自行获取资源 */
    private val isSharedCacheAvailable get() = YukiHook.Status.runtime == YukiHookRuntime.LIBXPOSED

    /** 状态栏通知图标容器 */
    @SuppressLint("StaticFieldLeak")
    private var notificationIconContainer: ViewGroup? = null

    /** 状态栏通知图标数组 */
    private var notificationIconInstances = ArrayList<View>()

    /** 媒体会话管理器 */
    private var mediaSessionManager: MediaSessionManager? = null

    /** 媒体通知 [View] */
    @SuppressLint("StaticFieldLeak")
    private var notificationPlayerView: View? = null

    /** 通知栏通知控制器 */
    private var notificationPresenter: Any? = null

    /** 通知图标管理器 - 状态栏、息屏等位置的通知图标由它创建 */
    private var iconManager: Any? = null

    /** 通知面板默认背景着色 [ColorStateList] */
    private var defaultNotifyPanelTintList: ColorStateList? = null

    /** 通知面板默认背景阴影效果强度 */
    private var defaultNotifyPanelElevation = -1f

    /** 仅监听一次主题壁纸颜色变化 */
    private var isWallpaperColorListenerSetUp = false

    /** 已注册的主题壁纸颜色监听，模块实例释放时注销 */
    private var wallpaperColorsListener: Pair<WallpaperManager, WallpaperManager.OnColorsChangedListener>? = null

    /** 当前模块实例加载时模块 APK 的最后更新时间 */
    private var moduleLastUpdateTime: Long? = null

    /** 是否已经使用过缓存刷新功能 */
    private var isUsingCachingMethod = false

    /** 模块定时更新服务未响应时的兜底提醒 */
    private var iconRuleUpdateFallbackJob: Job? = null

    /** 旧版宿主内当前的后台同步任务 */
    private var legacyIconRuleUpdateJob: Job? = null

    /** 记录已处理过的图标 [ImageView] - 值 true 表示本模块接管，false 表示交还系统；用于拦截判断与避免重复处理 */
    private val moduleStyledIcons = WeakHashMap<ImageView, Boolean>()

    /** 等待模块定时更新服务响应的最长时间 */
    private const val ICON_RULE_UPDATE_TIMEOUT = 60_000L

    /** 系统主题变化的配置标志位 - 同 `OplusExtraConfiguration.THEME_OLD_SKIN_CHANGED` */
    private const val THEME_CHANGED = 0x8000000

    /** 桌面图标样式或图标包变化的配置标志位 - 同 `OplusExtraConfiguration.UX_ICON_CONFIG_CHANGED` */
    private const val UX_ICON_CONFIG_CHANGED = 0x800000

    /**
     * 判断通知是否来自系统推送
     * @return [Boolean]
     */
    private val StatusBarNotification.isOplusPush get() = opPkg == PackageName.SYSTEM_FRAMEWORK && opPkg != packageName

    /**
     * 判断通知是否由系统生成 (ColorOS 16.1折叠通知)
     * @return [Boolean]
     */
    private fun isCollapseNotification(nfPackageName: String, contextPackageName: String): Boolean =
        contextPackageName == PackageName.SYSTEMUI && nfPackageName != contextPackageName

    /**
     * 判断通知背景是否为旧版本
     * @return [Boolean]
     */
    private val isOldNotificationBackground
        get() = NotificationBackgroundViewClass?.resolve()?.optional(silent = true)
            ?.firstMethodOrNull {
                name = "drawCustom"
                parameterCount = 2
            } != null

    /**
     * 判断通知是否为新版本
     * @return [Boolean]
     */
    private val isNewNotification
        get() = OplusNotificationHeaderViewWrapperExImpClass?.resolve()?.optional(silent = true)
            ?.firstMethodOrNull {
                name = "proxyOnContentUpdated"
                parameterCount = 1
            } != null

    private val isNotificationPresenter
        get() = StatusBarNotificationPresenterClass?.resolve()?.optional(silent = true)
            ?.firstMethodOrNull {
                name = "updateNotificationsOnDensityOrFontScaleChanged"
                emptyParameters()
            } != null

    /**
     * 打印日志
     * @param tag 标识
     * @param context 实例
     * @param nf 通知实例
     * @param isCustom 是否为通知优化生效图标
     * @param isGrayscale 是否为灰度图标
     */
    private fun loggerDebug(
        tag: String,
        context: Context,
        nf: StatusBarNotification?,
        isCustom: Boolean,
        isGrayscale: Boolean,
        contextPackageName: String,
        iconColor: Int
    ) {
        if (ConfigData.isEnableModuleLog) YLog.debug(
            msg = "(Processing $tag) ↓\n" +
                "[Title]: ${nf?.notification?.extras?.getString(Notification.EXTRA_TITLE)}\n" +
                "[Content]: ${nf?.notification?.extras?.getString(Notification.EXTRA_TEXT)}\n" +
                "[App Name]: ${context.appNameOf(packageName = nf?.packageName ?: "")}\n" +
                "[Package Name]: ${nf?.packageName}\n" +
                "[Sender Package Name]: ${nf?.opPkg}\n" +
                "[Context Package Name]: $contextPackageName\n" +
                "[Custom Icon]: $isCustom\n" +
                "[Grayscale Icon]: $isGrayscale\n" +
                "[From System Push]: ${nf?.isOplusPush}\n" +
                "[String]: ${nf?.notification}\n" +
                "[Color]: $iconColor"
        )
    }

    /**
     * 注册主题壁纸改变颜色监听
     *
     *  - 仅限在 Android 12 上注册
     * @param view 实例
     */
    private fun registerWallpaperColorChanged(view: View) = runInSafe {
        if (isWallpaperColorListenerSetUp.not() && AndroidVersion.isGreaterThan(AndroidVersion.R)) view.apply {
            val manager = WallpaperManager.getInstance(context)
            val listener = WallpaperManager.OnColorsChangedListener { _, _ -> refreshNotificationIcons() }
            manager.addOnColorsChangedListener(listener, handler)
            wallpaperColorsListener = manager to listener
        }
        isWallpaperColorListenerSetUp = true
    }

    /** 刷新状态栏小图标 */
    private fun refreshStatusBarIcons() = iconRuleScope.launch { refreshStatusBarIconsOnMain() }

    /** 在主线程读取当前通知来源，再将图标处理交给后台线程 */
    private fun refreshStatusBarIconsOnMain() = runInSafe {
        // 新版本的状态栏图标由 IconManager 创建，交给它重新创建
        if (isNewNotification) {
            refreshEntryIcons()
            return@runInSafe
        }
        val nfField = statusIconNotificationField ?: return@runInSafe
        val sRadiusField = statusIconRadiusField ?: return@runInSafe
        val sNfSizeField = statusIconSizeField ?: return@runInSafe
        val roundUtil = roundIconMethod?.copy().apply {
            if (this == null) YLog.error("Your system not support \"getRoundRectDrawable\"!")
        }?.of(roundIconCompanionField?.copy()?.get() ?: return@runInSafe) ?: return@runInSafe
        val notifications = activeNotificationEntries()?.mapNotNull { statusBarNotificationOfEntry(it) }.orEmpty()
        // 启动一个线程防止卡顿
        thread {
            (notificationIconContainer?.children?.toList() ?: notificationIconInstances.takeIf { it.isNotEmpty() })?.forEach {
                runInSafe {
                    // 得到通知实例
                    val nf = nfField.copy().of(it).get<StatusBarNotification>() ?: return@thread

                    // 得到原始通知图标
                    val iconDrawable = nf.notification.smallIcon.loadDrawable(it.context)
                        ?: return@thread YLog.warn("refreshStatusBarIcons got null smallIcon")
                    // 获取优化后的状态栏通知图标
                    compatStatusIcon(
                        context = it.context,
                        nf = nf,
                        isGrayscaleIcon = isGrayscaleIcon(it.context, iconDrawable),
                        packageName = nf.packageName,
                        drawable = iconDrawable,
                        notifications = notifications
                    ).also { pair ->
                        // 得到图标圆角
                        val sRadius = sRadiusField.copy().of(it).get<Float>() ?: return@thread

                        // 得到缩放大小
                        val sNfSize = sNfSizeField.copy().of(it).get<Int>() ?: return@thread

                        // 在主线程设置图标
                        it.post {
                            val drawable = roundUtil.invokeQuietly<Drawable>(pair.first, sRadius, sNfSize, sNfSize, it.context) ?: return@post
                            (it as? ImageView?)?.setImageDrawable(drawable)
                        }
                    }
                }
            }
        }
    }

    /** 刷新通知小图标 */
    private fun refreshNotificationIcons() = runInSafe {
        restoreNotificationPresenter()
        notificationPresenter?.asResolver()?.optional()?.firstMethodOrNull {
            name = "updateNotificationsOnDensityOrFontScaleChanged"
            emptyParameters()
        }?.invoke()
        modifyNotifyPanelAlpha(notificationPlayerView, isTint = true)
    }

    /** 由系统重新加载已存在的媒体面板图标，不等待下一次媒体数据更新 */
    private fun refreshMediaPanelIcons() = runInSafe {
        val players = MediaPlayerDataClass?.resolve()?.optional(silent = true)
            ?.firstFieldOrNull { name = "INSTANCE" }?.getQuietly<Any>()
            ?.asResolver()?.optional(silent = true) ?: return@runInSafe
        val keys = players.firstMethodOrNull { name = "dataKeys"; emptyParameters() }?.invoke<Set<*>>() ?: return@runInSafe
        val getPlayer = players.firstMethodOrNull { name = "getMediaPlayer"; parameters(String::class) } ?: return@runInSafe
        keys.toList().forEach { key ->
            runInSafe panelRefresh@{
                val panel = getPlayer.invoke<Any>(key)?.asResolver()?.optional(silent = true) ?: return@panelRefresh
                val data = panel.firstFieldOrNull { name = "mMediaData" }?.get<Any>() ?: return@panelRefresh
                val ext = panel.firstFieldOrNull { name = "mExt" }?.get<Any>()
                    ?.asResolver()?.optional(silent = true) ?: return@panelRefresh
                // 此入口会取消上次图标任务、重新读取原生应用图标并在主线程绑定，封面也交给系统处理
                ext.firstMethodOrNull {
                    name = "proxyBindArtworkAndColors"
                    parameterCount = 3
                }?.invoke(data, key, false)
            }
        }
    }

    /** 从当前窗口取得独立播放器，由系统取消旧图标任务并重新绑定，不缓存面板或 ViewHolder */
    private fun refreshQsMediaIcons() = runInSafe {
        val panelClass = QsMediaDetailPanelClass ?: return@runInSafe
        val manager = WindowManagerGlobalClass?.resolve()?.optional()?.firstMethodOrNull {
            name = "getInstance"
            emptyParameters()
        }?.invoke() ?: return@runInSafe
        val roots = manager.asResolver().optional().firstMethodOrNull {
            name = "getWindowViews"
            emptyParameters()
        }?.invoke<List<View>>() ?: return@runInSafe
        fun refresh(view: View) {
            if (panelClass.isInstance(view)) {
                val adapter = view.asResolver().optional().firstFieldOrNull { name = "adapter" }?.get() ?: return
                val holders = adapter.asResolver().optional().firstFieldOrNull { name = "mViewHolderList" }?.get<List<*>>() ?: return
                holders.filterNotNull().forEach { holder ->
                    val resolver = holder.asResolver().optional()
                    val data = resolver.firstMethodOrNull { name = "getMediaData"; emptyParameters() }?.invoke() ?: return@forEach
                    resolver.firstMethodOrNull { name = "bindMediaIcon"; parameterCount = 1 }?.invoke(data)
                }
            } else if (view is ViewGroup) view.children.forEach { refresh(it) }
        }
        roots.forEach { refresh(it) }
    }

    /**
     * 刷新通知媒体面板、控制中心独立播放器和媒体流体云卡片的应用图标
     *
     * 系统只在客户端首次初始化时加载应用图标，普通数据重发不会更新它
     * 在主线程从系统监听器现取客户端并重置初始化标记，再由系统的后台路径加载图标
     * 不缓存客户端，也不向系统队列添加持有模块对象的回调
     */
    private fun refreshMediaIcons() = iconRuleScope.launch {
        runInSafe {
            val dependency = DependencyClass?.resolve()?.optional(silent = true)
                ?.firstFieldOrNull { name = "sDependency" }?.getQuietly<Any>()
                ?.asResolver()?.optional(silent = true)
            // 热重载不会重跑 NotificationEntry.setSbn，需要从系统当前集合恢复原始图标来源
            val notifications = activeNotificationEntries()
            val sources = notifications?.mapNotNull { entry ->
                if (entry == null) return@mapNotNull null
                val nf = statusBarNotificationOfEntry(entry) ?: return@mapNotNull null
                entry to nf
            }
            if (sources != null) synchronized(appIconNotifications) {
                appIconNotifications.clear()
                sources.forEach { (entry, nf) -> appIconNotifications[entry] = nf }
            }
            refreshMediaPanelIcons()
            refreshQsMediaIcons()
            val manager = dependency?.firstFieldOrNull { name = "mMediaDataManager" }?.getQuietly<Any>()
                ?.asResolver()?.optional(silent = true)
                ?.firstMethodOrNull { name = "get"; emptyParameters() }?.invokeQuietly<Any>()
                ?.asResolver()?.optional(silent = true)
            val entries = manager?.firstFieldOrNull { name = "mediaEntries" }?.getQuietly<Map<*, *>>()
            val listeners = manager?.firstFieldOrNull { name = "mediaDataFilter" }?.getQuietly<Any>()
                ?.asResolver()?.optional(silent = true)?.firstMethodOrNull {
                    name = "getListeners"
                    emptyParameters()
                }?.invokeQuietly<Collection<*>>()
            val controller = listeners?.firstOrNull {
                it?.javaClass?.name == $$"com.oplus.systemui.media.seedling.OplusMediaSeedlingController$mediaDataUpdateListener$1"
            }?.asResolver()?.optional(silent = true)?.firstFieldOrNull { name = $$"this$0" }?.getQuietly<Any>()
                ?.asResolver()?.optional(silent = true)
            val clients = controller?.firstFieldOrNull { name = "mediaClients" }?.getQuietly<Map<*, *>>()
            val initialized = mediaClientInitializedField
            val onLoaded = mediaClientLoadedMethod
            if (entries.isNullOrEmpty() || clients == null || initialized == null || onLoaded == null) return@runInSafe
            clients.forEach { (key, client) ->
                val data = entries[key] ?: return@forEach
                if (client == null) return@forEach
                initialized.copy().of(client).set(false)
                onLoaded.copy().of(client).invoke(data)
            }
        }
    }

    /**
     * - 这个是修复彩色图标的关键核心代码判断
     *
     * 判断是否为灰度图标，默认使用模块算法，可切换到系统方案
     * @param context 实例
     * @param drawable 要判断的图标
     * @return [Boolean]
     */
    private fun isGrayscaleIcon(context: Context, drawable: Drawable) =
        NotificationIconTool.isGrayscaleIcon(context, drawable) { ContrastColorUtilClass }

    /**
     * 取 APP 当前在桌面上显示的图标 - 系统主题生效时为主题图标
     *
     * 统一使用 SystemUI 自身的上下文获取，ColorOS 只给白名单内的调用方返回主题图标，
     * 通知视图的上下文可能是通知所属 APP 的上下文
     * @param context 实例
     * @param packageName APP 包名
     * @return [Drawable] or null
     */
    private fun hostLauncherIconOf(context: Context, packageName: String) = (globalContext ?: context).launcherIconOf(packageName)

    /**
     * 判断通知小图标是否就是 APP 的桌面图标
     *
     * 只有资源图标能确认来源：对比资源 ID 与桌面启动 Activity、APP 声明的图标 (含圆形图标)，
     * 位图图标无法确认，一律视为不是
     * @param context 实例
     * @return [Boolean]
     */
    private fun StatusBarNotification.isLauncherSmallIcon(context: Context) = safeOfFalse {
        val icon = notification.smallIcon ?: return@safeOfFalse false
        if (icon.type != Icon.TYPE_RESOURCE || icon.resPackage != packageName) return@safeOfFalse false
        val activities = (globalContext ?: context).launcherActivitiesOf(packageName)
        val appInfo = activities.firstOrNull()?.applicationInfo ?: return@safeOfFalse false
        // iconRes、roundIconRes 为隐藏字段，分别是 Manifest 中声明的 icon 与 roundIcon
        val hiddenResIds = listOf("iconRes", "roundIconRes").mapNotNull { name ->
            appInfo.asResolver().optional(silent = true).firstFieldOrNull { this.name = name }?.getQuietly<Int>()
        }
        val resIds = activities.map { it.iconResource } + appInfo.icon + hiddenResIds
        resIds.any { it != 0 && it == icon.resId }
    }

    /**
     * 将系统推送和以桌面图标作为小图标的通知替换为 APP 当前的桌面图标，使其跟随系统主题
     *
     * 系统推送本身没有图标，其余无法确认来源的彩色图标保持原样
     * @param context 实例
     * @param iconDrawable 原始图标
     * @return [Drawable] 适配的图标
     */
    private fun StatusBarNotification.compatLauncherIcon(context: Context, iconDrawable: Drawable) = safeOf(iconDrawable) {
        if (isOplusPush || isLauncherSmallIcon(context))
            hostLauncherIconOf(context, packageName) ?: iconDrawable
        else iconDrawable
    }

    /**
     * 自动适配状态栏、通知栏自定义小图标
     * @param context 实例
     * @param isGrayscaleIcon 是否为灰度图标
     * @param packageName APP 包名
     * @return [Triple] - ([Drawable] 位图,[Int] 颜色,[Boolean] 是否为占位符图标)
     */
    private fun compatCustomIcon(context: Context, isGrayscaleIcon: Boolean, packageName: String) =
        NotificationIconTool.resolveCustomIcon(context, isGrayscaleIcon, packageName) { module.resources }

    /** 取系统当前的通知集合，后台调用不访问只允许主线程读取的 NotifPipeline */
    private fun activeNotificationEntries(): Collection<*>? {
        if (Looper.myLooper() != Looper.getMainLooper()) return null
        val dependency = dependencyInstanceField?.copy()?.getQuietly<Any>() ?: return null
        val lazyManager = dependencyMediaManagerField?.copy()?.of(dependency)?.getQuietly<Any>() ?: return null
        val manager = lazyMediaManagerGetMethod?.copy()?.of(lazyManager)?.invokeQuietly<Any>() ?: return null
        val pipeline = mediaManagerPipelineField?.copy()?.of(manager)?.getQuietly<Any>() ?: return null
        return pipelineNotificationsMethod?.copy()?.of(pipeline)?.invokeQuietly<Collection<*>>()
    }

    /** 选择通知组图标来源，不修改通知实体或系统的图标缓存 */
    private fun groupIconSource(context: Context, nf: StatusBarNotification, notifications: List<StatusBarNotification>? = null): Pair<StatusBarNotification, Drawable?> {
        if (nf.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0) return nf to null
        val entries = notifications?.asSequence()
            ?: activeNotificationEntries()?.asSequence()?.mapNotNull { statusBarNotificationOfEntry(it) }
            ?: return nf to null
        val children = entries.filter {
            it.groupKey == nf.groupKey && it.user == nf.user && it.packageName == nf.packageName &&
                it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
        }
        if (ConfigData.isEnableNotifyGroupSummaryIcon) {
            @Suppress("DiscouragedApi")
            val iconId = context.resources.getIdentifier("ic_notification_summary_auto", "drawable", PackageName.SYSTEM_FRAMEWORK)
            if (iconId != 0) {
                val icons = children.mapNotNull { it.notification.smallIcon }.iterator()
                if (!icons.hasNext()) return nf to null
                val firstIcon = icons.next()
                if (!icons.hasNext()) return nf to null
                // GroupHelper 也用 Icon.sameAs 比较原始图标，渠道 ID 不参与比较
                val sameAs = iconSameAsMethod?.copy()?.of(firstIcon) ?: return nf to null
                return if (icons.asSequence().any { sameAs.invokeQuietly<Boolean>(it) == false })
                    nf to context.resources.getDrawableCompat(iconId) else nf to null
            }
        }
        val child = children.maxByOrNull { it.postTime }
        return (child ?: nf) to null
    }

    /**
     * 自动适配状态栏小图标
     * @param context 实例
     * @param nf 通知实例
     * @param isGrayscaleIcon 是否为灰度图标
     * @param packageName APP 包名
     * @param drawable 原始图标
     * @param notifications 主线程读取的通知快照，供后台刷新使用
     * @return [Pair] - ([Drawable] 图标,[Boolean] 是否替换)
     */
    private fun compatStatusIcon(
        context: Context,
        nf: StatusBarNotification,
        isGrayscaleIcon: Boolean,
        packageName: String,
        drawable: Drawable,
        notifications: List<StatusBarNotification>? = null
    ): Pair<Drawable, Boolean> {
        val (source, summaryIcon) = groupIconSource(context, nf, notifications)
        if (summaryIcon != null) return summaryIcon to true
        if (source !== nf) {
            val childIcon = source.notification.smallIcon?.loadDrawable(context)
            if (childIcon != null) return compatStatusIcon(context, source, isGrayscaleIcon(context, childIcon), source.packageName, childIcon).first to true
        }
        return compatCustomIcon(context, isGrayscaleIcon, packageName).let {
            // 打印日志
            loggerDebug(tag = "Status Bar Icon",
                context,
                nf,
                isCustom = it.first != null && it.third.not(),
                isGrayscaleIcon,
                context.packageName,
                nf.notification.color)
            it.first?.let { e -> Pair(e, true) } ?: Pair(if (isGrayscaleIcon) drawable else nf.compatLauncherIcon(context, drawable), isGrayscaleIcon.not())
        }
    }

    /**
     * 自动适配通知栏小图标
     * @param context 实例
     * @param nf 通知实例
     * @param isGrayscaleIcon 是否为灰度图标
     * @param packageName APP 包名
     * @param drawable 原始图标
     * @param iconColor 原生图标颜色
     * @param iconView 图标 [ImageView]
     */
    private fun compatNotifyIcon(
        context: Context,
        nf: StatusBarNotification,
        isGrayscaleIcon: Boolean,
        packageName: String,
        drawable: Drawable,
        iconColor: Int,
        iconView: ImageView
    ): Unit = runInSafe {
        if (ConfigData.isEnableMediaNotifyIcon.not() && isMediaNotificationAOSP(nf.notification)) {
            moduleStyledIcons[iconView] = false
            return@runInSafe
        }
        val (source, summaryIcon) = groupIconSource(context, nf)
        if (summaryIcon != null) {
            // 系统摘要图标使用模块默认配色，不继承最后一条子通知的颜色
            iconView.setCustomNotifyIcon(context, Triple(null, 0, false), summaryIcon, 0)
            return@runInSafe
        }
        if (source !== nf) {
            val childIcon = source.notification.smallIcon?.loadDrawable(context)
            if (childIcon != null) {
                // 子通知按自己的规则、颜色和来源处理，不改写摘要通知
                iconView.setImageDrawable(childIcon)
                compatNotifyIcon(context, source, isGrayscaleIcon(context, childIcon), source.packageName, childIcon, source.notification.color, iconView)
                return@runInSafe
            }
        }
        // 系统已将头像和应用图标合成，此处只替换角标，不覆盖整个图标
        if (DrawableWithBadgeClass?.isInstance(iconView.drawable) == true) {
            moduleStyledIcons[iconView] = false
            return@runInSafe
        }
        val realPackageName = if (nf.isOplusPush || isCollapseNotification(nf.packageName, packageName)) nf.packageName else packageName
        compatCustomIcon(context, isGrayscaleIcon, realPackageName).also { customTriple ->
            when {
                ConfigData.isEnableNotifyIconForceAppIcon -> iconView.apply {
                    // 标记为已处理但非本模块接管
                    moduleStyledIcons[this] = false
                    // 重新设置图标
                    setImageDrawable(hostLauncherIconOf(context, realPackageName))
                    // 设置默认样式
                    setDefaultNotifyIconViewStyle()
                }
                (customTriple.first != null && customTriple.third.not()) || isGrayscaleIcon ->
                    iconView.setCustomNotifyIcon(context, customTriple, drawable, iconColor)
                else -> iconView.apply {
                    // 标记为已处理但非本模块接管
                    moduleStyledIcons[this] = false
                    // 重新设置图标
                    setImageDrawable(nf.compatLauncherIcon(context, drawable))
                    // 设置默认样式
                    setDefaultNotifyIconViewStyle()
                }
            }
            // 是否为通知优化生效图标
            val isCustom = customTriple.first != null && customTriple.third.not()
            // 打印日志
            loggerDebug(tag = "Notification Panel Icon",
                iconView.context,
                nf,
                isCustom = isCustom,
                isGrayscaleIcon,
                realPackageName,
                customTriple.second.takeIf { it != 0 } ?: iconColor.takeIf { it != 0 } ?: 0)
        }
    }

    /** 将图标的背景和着色交给模块的自绘 Drawable */
    private fun ImageView.setCustomNotifyIcon(context: Context, customTriple: Triple<Drawable?, Int, Boolean>, drawable: Drawable, iconColor: Int) {
        // 标记为本模块接管（兜底判断/防止重复处理用）
        moduleStyledIcons[this] = true
        // 背景与图标都交由自绘 Drawable 处理，保留宿主的缩放方式和内边距
        clipToOutline = false
        background = null
        clearColorFilter()
        // 图标视图尺寸
        val viewSizePx = layoutParams?.width?.takeIf { it > 0 } ?: width.takeIf { it > 0 } ?: 0
        setImageDrawable(NotificationIconTool.createNotificationIcon(context, customTriple, drawable, iconColor, viewSizePx))
    }

    /** 根据通知实体更新折叠通知组的可见图标 */
    private fun compatGroupIcon(entry: Any?, iconView: ImageView?) {
        val nf = statusBarNotificationOfEntry(entry) ?: return
        if (nf.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 || iconView == null) return
        val context = iconView.context
        val drawable = nf.notification.smallIcon?.loadDrawable(context) ?: return
        compatNotifyIcon(context, nf, isGrayscaleIcon(context, drawable), nf.packageName, drawable, nf.notification.color, iconView)
    }

    /** 在 ColorOS 16 的组成员变化后更新同组的折叠、展开图标 */
    private fun updateLegacyGroupIcons(container: Any?) {
        if (container == null) return
        val row = groupContainingRowMethod?.copy()?.of(container)?.invoke<Any>() ?: return
        val entry = notificationRowEntryMethod?.copy()?.of(row)?.invoke<Any>() ?: return
        val header = groupHeaderMethod?.copy()?.of(container)?.invoke<Any>()
        val ext = groupExtMethod?.copy()?.of(container)?.invoke<Any>()
        val collapsedHeader = ext?.asResolver()?.optional(silent = true)?.firstFieldOrNull { name = "oplusHeaderWrapper" }?.get<Any>()
        listOfNotNull(header, collapsedHeader).forEach { wrapper ->
            val iconView = notificationWrapperIconField?.copy()?.of(wrapper)?.get<ImageView>()
            compatGroupIcon(entry, iconView)
        }
    }

    /**
     * 自动适配锁屏岛 (锁屏胶囊) 图标
     *
     * 处理方式与 [compatNotifyIcon] 保持一致
     * @param args 锁屏岛图标数据的构造方法参数
     * @return [Drawable] or null - 为 null 时交还系统处理
     */
    private fun compatCapsuleIcon(args: Array<Any?>) = safeOfNull {
        val context = globalContext ?: return@safeOfNull null
        // 媒体图标没有通知实体和 smallIcon，先匹配单色规则，再回退到当前桌面图标
        if (args[7] == true) {
            val packageName = args[1] as? String ?: return@safeOfNull null
            val userId = (args[0] as? String)?.removePrefix("$packageName-")?.toIntOrNull()
            val nf = notificationOfAppIcon(packageName, userId = userId)
            return@safeOfNull compatAppIconDrawable(
                context, packageName, nf?.notification?.smallIcon?.loadDrawable(context),
                capsuleIconSizeOf(context), nf?.notification?.color ?: 0
            )
        }
        val smallIcon = (args[3] as? Icon)?.loadDrawable(context) ?: return@safeOfNull null
        val nf = statusBarNotificationOfEntry(args[6]) ?: return@safeOfNull null
        compatSmallIconDrawable(context, nf, smallIcon, capsuleIconSizeOf(context))
    }

    /**
     * 从当前通知中找回应用图标对应的原始通知，媒体图标使用会话 token 作为 key
     */
    private fun notificationOfAppIcon(packageName: String, key: String? = null, userId: Int? = null): StatusBarNotification? {
        @Suppress("DEPRECATION")
        val notifications = synchronized(appIconNotifications) { appIconNotifications.values.toList() }
            .filter { it.packageName == packageName && (userId == null || it.userId == userId) }
        return if (key != null) notifications.firstOrNull {
            it.key == key || "${it.packageName}${it.uid}${it.id}" == key ||
                it.notification.extras.getParcelableCompat<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)?.toString() == key
        } else notifications.firstOrNull { isMediaNotificationAOSP(it.notification) }
    }

    /**
     * 应用图标位置共用的适配：保留原始单色图标，按覆盖设置应用规则，最后回退到图标包
     */
    private fun compatAppIconDrawable(
        context: Context,
        packageName: String,
        smallIcon: Drawable?,
        sizePx: Int,
        iconColor: Int = 0,
        fallbackToAppIcon: Boolean = true,
        isUseMaterial3Style: Boolean = ConfigData.isEnableMd3NotifyIconStyle
    ): Drawable? {
        val isGrayscaleIcon = smallIcon?.let { isGrayscaleIcon(context, it) } == true
        val customTriple = compatCustomIcon(context, isGrayscaleIcon, packageName)
        return when {
            ConfigData.isEnableNotifyIconForceAppIcon -> hostLauncherIconOf(context, packageName)
            (customTriple.first != null && customTriple.third.not()) || isGrayscaleIcon ->
                NotificationIconTool.createNotificationIcon(context, customTriple, smallIcon ?: customTriple.first!!, iconColor, sizePx, isUseMaterial3Style)
            fallbackToAppIcon -> hostLauncherIconOf(context, packageName)
            else -> null
        }
    }

    /**
     * 适配通知媒体面板的应用图标，在系统主线程绑定前替换待写入的图标
     *
     * 面板在异步加载完成后才写入 ImageView，在外层 bind 返回时替换会被后续写入覆盖
     * @param binder 系统写入封面与应用图标的协程实例
     */
    private fun compatMediaPanelIcon(binder: Any) = runInSafe {
        if (ConfigData.isEnableMediaNotifyIcon.not()) return@runInSafe
        val binding = binder.asResolver().optional(silent = true)
        val data = binding.firstFieldOrNull { name = $$"$data" }?.getQuietly<Any>()
            ?.asResolver()?.optional(silent = true) ?: return@runInSafe
        val panel = binding.firstFieldOrNull { name = $$"$this_apply" }?.getQuietly<Any>()
            ?.asResolver()?.optional(silent = true) ?: return@runInSafe
        val holder = panel.firstFieldOrNull { name = "mMediaViewHolder" }?.getQuietly<Any>()
            ?.asResolver()?.optional(silent = true) ?: return@runInSafe
        val iconView = holder.firstMethodOrNull { name = "getAppIcon" }?.invokeQuietly<ImageView>() ?: return@runInSafe
        val context = globalContext ?: iconView.context
        val packageName = data.firstMethodOrNull { name = "getPackageName" }?.invokeQuietly<String>() ?: return@runInSafe
        val key = data.firstMethodOrNull { name = "getNotificationKey" }?.invokeQuietly<String>()
        val userId = data.firstMethodOrNull { name = "getUserId" }?.invokeQuietly<Int>()
        val nf = notificationOfAppIcon(packageName, key, userId)
        val smallIcon = (nf?.notification?.smallIcon
            ?: data.firstMethodOrNull { name = "getAppIcon" }?.invokeQuietly<Icon>())?.loadDrawable(context)
        val sizePx = iconView.width.takeIf { it > 0 }
            ?: iconView.layoutParams?.width?.takeIf { it > 0 } ?: NotificationIconTool.headerIconSizeOf(context)
        val drawable = compatAppIconDrawable(context, packageName, smallIcon, sizePx, nf?.notification?.color ?: 0) ?: return@runInSafe
        binding.firstFieldOrNull { name = $$"$srcIcon" }?.getQuietly<Any>()
            ?.asResolver()?.optional(silent = true)?.firstFieldOrNull { name = "element" }?.setQuietly(drawable)
    }

    /**
     * 在流体云插件的通知入口替换通知副本的小图标，避免修改宿主使用的原始通知
     *
     * 插件优先读取 oplus_small_icon，因此需要与 smallIcon 一起替换
     */
    private fun compatSeedlingNotification(context: Context, nf: StatusBarNotification): StatusBarNotification? {
        if (ConfigData.isEnableMediaNotifyIcon.not() && isMediaNotificationAOSP(nf.notification)) return null
        val smallIcon = nf.notification.smallIcon?.loadDrawable(context)
        val sizePx = NotificationIconTool.headerIconSizeOf(context)
        val drawable = compatAppIconDrawable(context, nf.packageName, smallIcon, sizePx, nf.notification.color) ?: return null
        val copy = nf.clone()
        val icon = Icon.createWithBitmap(drawable.toBitmap(sizePx, sizePx))
        val smallIconField = copy.notification.asResolver().optional().firstFieldOrNull { name = "mSmallIcon" } ?: return null
        smallIconField.set(icon)
        copy.notification.extras.putParcelable("oplus_small_icon", icon)
        return copy
    }

    /**
     * 插件使用独立 ClassLoader，在连接时安装稳定通知入口的 Hook
     */
    private fun hookSeedlingIcons(plugin: Any?, context: Context?) = runInSafe {
        val loader = plugin?.javaClass?.classLoader ?: return@runInSafe
        val handlerClass = "com.oplus.systemui.plugins.seedling.plugin.process.RequestHandler".toClassOrNull(loader) ?: return@runInSafe
        if (seedlingIconHandlers.add(handlerClass).not()) return@runInSafe
        handlerClass.resolve().optional(silent = true).apply {
            listOf("notificationAdded", "notificationUpdated").forEach { methodName ->
                firstMethodOrNull {
                    name = methodName
                    parameters(Bundle::class)
                }?.hook()?.before {
                    val realContext = globalContext ?: context ?: return@before
                    val bundle = firstArg().get<Bundle>() ?: return@before
                    val nf = bundle.getParcelableCompat<StatusBarNotification>("sbn") ?: return@before
                    val copy = compatSeedlingNotification(realContext, nf) ?: return@before
                    firstArg().set(Bundle(bundle).apply { putParcelable("sbn", copy) })
                }
            }
        }
    }

    /**
     * 生成媒体流体云卡片的应用图标 URI，保留系统原有的文件共享方式
     */
    private fun compatMediaAppIcon(context: Context, mediaData: Any?): Uri? = safeOfNull {
        if (ConfigData.isEnableMediaNotifyIcon.not()) return@safeOfNull null
        val data = mediaData?.asResolver()?.optional(silent = true) ?: return@safeOfNull null
        val packageName = data.firstMethodOrNull { name = "getPackageName" }?.invokeQuietly<String>() ?: return@safeOfNull null
        val userId = data.firstMethodOrNull { name = "getUserId" }?.invokeQuietly<Int>()
        val token = data.firstMethodOrNull { name = "getToken" }?.invokeQuietly<Any>()
        val nf = notificationOfAppIcon(packageName, token?.toString(), userId)
        val drawable = compatAppIconDrawable(
            context, packageName, nf?.notification?.smallIcon?.loadDrawable(context),
            NotificationIconTool.headerIconSizeOf(context), nf?.notification?.color ?: 0
        ) ?: return@safeOfNull null
        MediaFileUtilClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "convertBitmapToUri"
            parameterCount = 3
        }?.invokeQuietly<Uri>(context, drawable.toBitmap(NotificationIconTool.headerIconSizeOf(context), NotificationIconTool.headerIconSizeOf(context)), "${packageName}_app_icon.png")
    }

    /**
     * 自动适配全屏应用通知轻反馈图标
     *
     * 只替换应用图标，头像保持不变：有头像时 [builder] 的图标是头像的角标，没有头像时就是主图标
     * @param context 实例
     * @param entry 通知实体
     * @param builder 系统生成的 `FullScreenBanner.Builder`
     */
    private fun compatBannerBuilder(context: Context?, entry: Any?, builder: Any?) = runInSafe {
        val nf = statusBarNotificationOfEntry(entry) ?: return@runInSafe
        val realContext = globalContext ?: context ?: return@runInSafe
        val smallIcon = nf.notification.smallIcon?.loadDrawable(realContext) ?: return@runInSafe
        val icon = compatSmallIconDrawable(realContext, nf, smallIcon, sizePx = 0) ?: return@runInSafe
        val resolver = builder?.asResolver()?.optional(silent = true) ?: return@runInSafe
        resolver.firstFieldOrNull { name = "mIcon" }?.setQuietly(icon)
        resolver.firstFieldOrNull { name = "mLargeIconWithBadge" }?.getQuietly<Drawable>()
            ?.takeIf { DrawableWithBadgeClass?.isInstance(it) == true }
            ?.asResolver()?.optional(silent = true)?.firstMethodOrNull {
                name = "setBadge"
                parameterCount = 2
            }?.invokeQuietly(icon, null)
    }

    /**
     * 自动适配息屏通知图标
     *
     * 息屏与锁屏岛共用图标数据，只在交给息屏插件时替换，关闭适配时使用系统原始图标，调用后恢复锁屏岛图标
     * @param updateIcons 系统向息屏插件传递图标的调用
     * @return 系统调用的返回值
     */
    private fun compatAodIconData(updateIcons: () -> Any?): Any? {
        val isEnabled = ConfigData.isEnableAodNotifyIcon
        val restoreIcons = ArrayList<() -> Unit>()
        runInSafe {
            val context = globalContext
            val dispatcherClass = LockScreenNotificationDispatcherClass ?: return@runInSafe
            val dispatcher = DependencyExClass?.resolve()?.optional(silent = true)
                ?.firstFieldOrNull { name = "sDependency" }?.getQuietly<Any>()
                ?.asResolver()?.optional(silent = true)?.firstMethodOrNull {
                    name = "getDependency"
                    parameters(Class::class)
                }?.invokeQuietly<Any>(dispatcherClass)?.asResolver()?.optional(silent = true)
                ?: return@runInSafe
            val iconDataList = dispatcher.firstMethodOrNull { name = "getLockScreenNotificationIconData" }?.invokeQuietly<Any>()
                ?.asResolver()?.optional(silent = true)?.firstMethodOrNull { name = "getValue" }?.invokeQuietly<List<*>>()
                ?: return@runInSafe
            val entries = if (isEnabled) dispatcher.firstMethodOrNull { name = "getNotificationListOnKg" }?.invokeQuietly<List<*>>()
                ?: emptyList() else emptyList<Any?>()
            iconDataList.forEach { iconData ->
                val data = iconData?.asResolver()?.optional(silent = true) ?: return@forEach
                val icon = data.firstMethodOrNull { name = "getIcon" }?.invoke<Drawable>()
                val fallback = if (isEnabled || icon !is NotificationIconTool.LockScreenIconDrawable) icon else icon.original
                val key = data.firstMethodOrNull { name = "getKey" }?.invokeQuietly<String>()
                val nf = if (isEnabled && key != null) statusBarNotificationOfKey(entries, key) else null
                val drawable = if (context != null && nf != null)
                    compatAodBitmap(context, nf)?.toDrawable(context.resources) ?: fallback else fallback
                if (drawable === icon) return@forEach
                val setter = data.firstMethodOrNull { name = "setIcon" } ?: return@forEach
                restoreIcons.add { setter.invoke(icon) }
                setter.invoke(drawable)
            }
        }
        return updateIcons().also { restoreIcons.forEach { it() } }
    }

    /**
     * 自动适配息屏通知图标并转换为位图，息屏的各个位置共用
     * @param context 实例
     * @param nf 通知实例
     * @return [Bitmap] or null - 为 null 时交还系统处理
     */
    private fun compatAodBitmap(context: Context, nf: StatusBarNotification): Bitmap? {
        if (ConfigData.isEnableAodNotifyIcon.not()) return null
        return safeOfNull {
            val smallIcon = nf.notification.smallIcon?.loadDrawable(context) ?: return@safeOfNull null
            compatSmallIconDrawable(context, nf, smallIcon, sizePx = 0)?.toBitmap()
        }
    }

    /**
     * 按息屏图标数据的 key 从锁屏通知列表里取通知实例
     *
     * key 由 “包名 + uid + 通知 ID” 拼接，被折叠成组的通知取不到同 ID 的实例时按 “包名 + uid” 匹配
     * @param entries 锁屏通知列表 (`PipelineEntry`)
     * @param key 息屏图标数据的 key
     * @return [StatusBarNotification] or null
     */
    private fun statusBarNotificationOfKey(entries: List<*>, key: String): StatusBarNotification? {
        val notifications = entries.mapNotNull { entry ->
            statusBarNotificationOfEntry(
                entry?.asResolver()?.optional(silent = true)?.firstMethodOrNull {
                    name = "getRepresentativeEntry"
                }?.invokeQuietly<Any>()
            )
        }
        return notifications.firstOrNull { "${it.packageName}${it.uid}${it.id}" == key }
            ?: notifications.firstOrNull { key.startsWith("${it.packageName}${it.uid}") }
    }

    /**
     * 取通知实体的通知实例
     * @param entry `NotificationEntry` 实例
     * @return [StatusBarNotification] or null
     */
    private fun statusBarNotificationOfEntry(entry: Any?) =
        notificationEntrySbnMethod?.copy()?.of(entry)?.invokeQuietly<StatusBarNotification>()

    /**
     * 自动适配通知头像右下角的应用图标角标
     *
     * 系统会把头像和应用图标合成为一个 [DrawableWithBadgeClass]，此处只替换其中的角标，头像保持不变
     * @param headerWrapperExImp [OplusNotificationHeaderViewWrapperExImpClass] 实例
     * @param drawable 系统合成后的图标
     */
    private fun compatHeaderBadge(headerWrapperExImp: Any?, drawable: Drawable?) = runInSafe {
        if (DrawableWithBadgeClass?.isInstance(drawable) != true) return@runInSafe
        val (base, iconView) = headerIconOfEx(headerWrapperExImp)
        val nf = statusBarNotificationOf(base) ?: return@runInSafe
        val context = iconView?.context ?: return@runInSafe
        val smallIcon = nf.notification.smallIcon?.loadDrawable(context) ?: return@runInSafe
        val badge = compatSmallIconDrawable(context, nf, smallIcon, sizePx = 0, isUseMaterial3Style = true) ?: return@runInSafe
        drawable?.let { badgeDrawableSetBadgeMethod?.copy()?.of(it)?.invokeQuietly(badge, null) }
    }

    /**
     * 自动适配通知小图标 - 通知栏、锁屏岛、头像角标等需要小图标的位置共用
     *
     * 处理方式与 [compatNotifyIcon] 保持一致
     * @param context 实例
     * @param nf 通知实例
     * @param smallIcon 原始小图标
     * @param sizePx 图标视图尺寸 (px) - 未知时为 0
     * @param isUseMaterial3Style 是否使用 M3 风格，默认跟随设置
     * @return [Drawable] or null - 为 null 时交还系统处理
     */
    private fun compatSmallIconDrawable(
        context: Context,
        nf: StatusBarNotification,
        smallIcon: Drawable,
        sizePx: Int,
        isUseMaterial3Style: Boolean = ConfigData.isEnableMd3NotifyIconStyle
    ): Drawable? {
        if (isMediaNotification(context, nf.notification, context.packageName)) return null
        return compatAppIconDrawable(
            context, nf.packageName, smallIcon, sizePx, nf.notification.color,
            fallbackToAppIcon = nf.isOplusPush || nf.isLauncherSmallIcon(context),
            isUseMaterial3Style = isUseMaterial3Style
        )
    }

    /**
     * 按系统状态栏通知图标尺寸生成位图，保留原始宽高比，不放大小图标
     * @param context 系统界面实例
     * @param drawable 要转换的图标
     * @return [Bitmap] 状态栏图标位图
     */
    @Suppress("DiscouragedApi")
    private fun statusIconBitmapOf(context: Context, drawable: Drawable): Bitmap {
        val size = listOf("notification_round_rect_icon_zoom_size", "status_bar_icon_size").firstNotNullOfOrNull { name ->
            context.resources.getIdentifier(name, "dimen", context.packageName)
                .takeIf { it != 0 }?.let { context.resources.getDimensionPixelSize(it) }?.takeIf { it > 0 }
        } ?: 24.toPx(context)
        val width = drawable.intrinsicWidth
        val height = drawable.intrinsicHeight
        if (width <= 0 || height <= 0) return drawable.toBitmap(size, size)
        val scale = minOf(1.0, size.toDouble() / maxOf(width, height))
        return drawable.toBitmap((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
    }

    /**
     * 取锁屏岛图标尺寸
     * @param context 实例
     * @return [Int] 图标尺寸 (px) - 获取失败为 0
     */
    @Suppress("DiscouragedApi")
    private fun capsuleIconSizeOf(context: Context) =
        listOf("capsule_icon_size", "keyguard_notification_capsule_icon_width").firstNotNullOfOrNull { name ->
            context.resources.getIdentifier(name, "dimen", context.packageName)
                .takeIf { it != 0 }?.let { context.resources.getDimensionPixelSize(it) }
        } ?: 0

    /**
     * 取通知头部包装器的图标 EX [ImageView]
     * @param headerWrapperExImp [OplusNotificationHeaderViewWrapperExImpClass] 实例
     * @return [Pair]<[Any] or null, [ImageView] or null>
     */
    private fun headerIconOfEx(headerWrapperExImp: Any?): Pair<Any?, ImageView?> {
        val base = headerWrapperExImp?.let { headerBaseMethod?.copy()?.of(it)?.invokeQuietly<Any>() }
        val iconView = base?.let { notificationWrapperIconField?.copy()?.of(it)?.getQuietly<ImageView>() }
        return base to iconView
    }

    /**
     * 判断通知头部是否由系统合成头像与应用图标角标
     *
     * 名单内的应用带有头像大图标时，系统会把头像和应用图标合成为头部图标
     * @param headerWrapperExImp [OplusNotificationHeaderViewWrapperExImpClass] 实例
     * @return [Boolean]
     */
    private fun isHeaderBadgeComposite(headerWrapperExImp: Any?) = safeOfFalse {
        if (NotificationConversationTemplateViewWrapperClass?.isInstance(headerIconOfEx(headerWrapperExImp).first) == true)
            return@safeOfFalse false
        val hasAvatar = headerWrapperExImp?.let { headerRightIconField?.copy()?.of(it)?.getQuietly<ImageView>() }?.drawable != null
        val packageName = statusBarNotificationOf(headerIconOfEx(headerWrapperExImp).first)?.packageName
        if (hasAvatar.not() || packageName == null) return@safeOfFalse false
        badgePackagesInstanceMethod?.copy()?.invokeQuietly<Any>()
            ?.let { badgePackagesContainsMethod?.copy()?.of(it)?.invokeQuietly<Boolean>(packageName) } == true
    }

    /**
     * 取通知头部包装器所属的通知实例
     * @param base [NotificationHeaderViewWrapperClass] 实例
     * @return [StatusBarNotification] or null
     */
    private fun statusBarNotificationOf(base: Any?): StatusBarNotification? {
        val row = notificationWrapperRowField?.copy()?.of(base)?.get()
        return notificationRowEntryMethod?.copy()
            ?.of(row)?.invokeQuietly()?.let {
                notificationEntrySbnMethod?.copy()?.of(it)?.invoke<StatusBarNotification>()
            }
    }

    /**
     * 取通知头部包装器的图标 [ImageView]
     * @param headerWrapperExImp [OplusNotificationHeaderViewWrapperExImpClass] 实例
     * @return [ImageView] or null
     */
    private fun headerIconOf(headerWrapperExImp: Any?) = headerIconOfEx(headerWrapperExImp).second

    private fun compatConversationIcon(wrapper: Any) = runInSafe {
        val iconView = notificationWrapperIconField?.copy()?.of(wrapper)?.get<ImageView>() ?: return@runInSafe
        val nf = statusBarNotificationOf(wrapper) ?: return@runInSafe
        val context = iconView.context
        val smallIcon = nf.notification.smallIcon?.loadDrawable(context) ?: return@runInSafe
        val drawable = compatSmallIconDrawable(context, nf, smallIcon, sizePx = 0, isUseMaterial3Style = true) ?: smallIcon
        iconView.apply {
            moduleStyledIcons[this] = true
            clipToOutline = false
            background = null
            setPadding(0)
            colorFilter = null
            imageTintList = null
            setImageDrawable(drawable)
        }
        // 原生底板是独立的 ImageView，保留 Drawable 供重要会话动画使用，只停用其绘制
        conversationBadgeBackgroundField?.copy()?.of(wrapper)?.get<ImageView>()?.imageAlpha = 0
    }

    /**
     * 对通知头部图标应用本模块样式
     * @param headerWrapperExImp [OplusNotificationHeaderViewWrapperExImpClass] 实例
     */
    private fun styleHeaderIcon(headerWrapperExImp: Any?) = runInSafe {
        val (base, iconView) = headerIconOfEx(headerWrapperExImp)
        if (base == null || iconView == null) return@runInSafe
        if (NotificationConversationTemplateViewWrapperClass?.isInstance(base) == true) {
            compatConversationIcon(base)
            return@runInSafe
        }
        if (isHeaderBadgeComposite(headerWrapperExImp)) {
            moduleStyledIcons[iconView] = false
            return@runInSafe
        }
        val nf = statusBarNotificationOf(base) ?: return@runInSafe
        val context = iconView.context
        nf.notification?.also {
            it.smallIcon.loadDrawable(context)?.also { iconDrawable ->
                compatNotifyIcon(
                    context = context,
                    nf = nf,
                    isGrayscaleIcon = isGrayscaleIcon(context, iconDrawable),
                    packageName = context.packageName,
                    drawable = iconDrawable,
                    iconColor = it.color,
                    iconView = iconView
                )
            }
        }
    }

    /**
     * 设置通知面板背景透明度
     * @param view 背景 View 实例
     * @param drawable 背景实例
     * @param isTint 是否着色 [view]
     */
    private fun modifyNotifyPanelAlpha(view: View?, drawable: Drawable? = null, isTint: Boolean = false) {
        if (view == null) return
        if (defaultNotifyPanelTintList == null) defaultNotifyPanelTintList = view.backgroundTintList
        if (defaultNotifyPanelElevation < 0f) defaultNotifyPanelElevation = view.elevation
        val isEnable = ConfigData.isEnableNotifyPanelAlpha
        val currentAlpha = ConfigData.notifyPanelAlphaLevel
        val currentColor = if (view.context?.isSystemInDarkMode == true) 0xFF404040.toInt() else 0xFFFAFAFA.toInt()
        // 设置通知面板背景透明度
        when {
            isEnable.not() -> {
                if (isTint) view.backgroundTintList = defaultNotifyPanelTintList
                else drawable?.setTintList(defaultNotifyPanelTintList)
            }
            isTint.not() && view.parent?.parent?.javaClass?.name?.contains("ChildrenContainer") == true -> drawable?.alpha = 0
            else -> {
                currentColor.colorAlphaOf(currentAlpha / 100f).also {
                    if (isTint) view.backgroundTintList = ColorStateList.valueOf(it)
                    else drawable?.setTint(it)
                }
            }
        }
        // 移除阴影效果
        view.elevation = if (isEnable) 0f else defaultNotifyPanelElevation
    }

    /** 设置默认通知栏通知图标样式 */
    @SuppressLint("ReplaceWithViewOutlineProviderExtension")
    private fun ImageView.setDefaultNotifyIconViewStyle() {
        // 设置裁切到边界
        clipToOutline = true
        // 设置一个圆角轮廓裁切
        outlineProvider { view, outline ->
            outline.setRoundRect(
                0, 0,
                view.width, view.height, 3.toPx(context).toFloat()
            )
        }
        // 清除图标间距
        setPadding(0)
        // 清除背景
        background = null
        // 清除着色
        colorFilter = null
    }

    /** 注册生命周期 */
    private fun registerLifecycle() {
        registerAppLifecycle {
            registerReceiver(IconRuleManagerTool.ACTION_CANCEL_SYNC, exported = false) { context, _ ->
                legacyIconRuleUpdateJob?.cancel()
                IconRuleManagerTool.dismissSyncing(context)
            }
            // 解锁后重新刷新状态栏图标防止系统重新设置它
            registerReceiver(Intent.ACTION_USER_PRESENT) { _, _ -> if (isUsingCachingMethod) refreshStatusBarIcons() }
            // 注册定时监听
            registerReceiver(Intent.ACTION_TIME_TICK) { context, _ ->
                if (ConfigData.isEnableNotifyIconFix && ConfigData.isEnableNotifyIconFixAuto) {
                    val timestamp = System.currentTimeMillis()
                    val nowTime = timestamp.stampToDate(format = "HH:mm")
                    val today = timestamp.stampToDate(format = "yyyy-MM-dd")
                    // 息屏 Doze 时 TIME_TICK 会被合并为几分钟一次，可能错过设定的那一分钟，
                    // 所以过了设定时间后当天的任意一次 TIME_TICK 都可以补触发，两者均为补零的 "HH:mm" 可直接比较
                    val preferences = preferences.native()
                    if (nowTime >= ConfigData.notifyIconFixAutoTime && today != preferences.getString(LAST_AUTO_UPDATE_DATE)) {
                        preferences.edit { putString(LAST_AUTO_UPDATE_DATE, today) }
                        requestIconRuleUpdate(context)
                    }
                }
            }
            // 注册发送适配新的 APP 图标通知监听
            registerReceiver(IntentFilter().apply {
                addDataScheme("package")
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
            }) { context, intent ->
                intent.data?.schemeSpecificPart?.also { packageName ->
                    if (intent.action.equals(Intent.ACTION_PACKAGE_REPLACED)) ActivationPromptTool.prompt(
                        context, packageName,
                        isReloaded = moduleLastUpdateTime != null && context.appLastUpdateTimeOf(packageName) == moduleLastUpdateTime,
                        resources = module.resources
                    )
                    if (intent.action.equals(Intent.ACTION_PACKAGE_REPLACED).not() &&
                        intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                    ) return@registerReceiver
                    if (ConfigData.isEnableNotifyIconFix && ConfigData.isEnableNotifyIconFixNotify)
                        when (intent.action) {
                            Intent.ACTION_PACKAGE_ADDED -> {
                                if (IconRuleManagerTool.getIcon(packageName) == null)
                                    IconAdaptationTool.pushNewAppSupportNotify(context, packageName, module.resources)
                            }
                            Intent.ACTION_PACKAGE_REMOVED -> IconAdaptationTool.removeNewAppSupportNotify(context, packageName)
                        }
                }
            }
        }
        // 宿主首次就绪和模块热重载后统一初始化
        withApplicationReady { application ->
            globalContext = application
            moduleLastUpdateTime = application.appLastUpdateTimeOf(BuildConfigWrapper.APPLICATION_ID)
            iconRuleScope.launch {
                restoreNotificationPresenter()
                // 从模块共享文件恢复 ANIP 快照
                globalContext?.let { refreshIconData(it) }
                if (ActivationPromptTool.isPrompting(application))
                    ActivationPromptTool.prompt(application, BuildConfigWrapper.APPLICATION_ID, isReloaded = true, resources = module.resources)
            }
        }
        // 模块页面进入前台后移除更新激活提醒通知
        SystemUITool.Host.onDismissActivationPrompt(param = this) {
            globalContext?.let { ActivationPromptTool.dismiss(it) }
        }
        // 刷新图标缓存
        SystemUITool.Host.onRefreshSystemUI(param = this) { recachingPrefs(it) }
        // 透明度设置只刷新通知面板
        SystemUITool.Host.onRefreshNotificationPanel(param = this) { recachingPrefs(isRefreshNotificationPanelOnly = true) }
        // 模块获取资源并写入共享文件后发送刷新命令，SystemUI 从共享文件重新装载
        SystemUITool.Host.onRefreshIconData(param = this) { version, result ->
            recachingPrefs(isRefreshCacheOnly = true)
            globalContext?.let { refreshIconData(it, requestedVersion = version, result = result) } ?: result(false)
        }
        // 模块获取已安装的应用，用于展示通知图标优化名单的适配情况
        SystemUITool.Host.onPushInstalledApps(param = this) {
            globalContext?.let { IconAdaptationTool.obtainInstalledApps(it) } ?: arrayListOf()
        }
        // 模块获取未收录应用的图标
        SystemUITool.Host.onPushAppIcons(param = this) { packageName ->
            globalContext?.let { IconAdaptationTool.obtainAppIconData(it, packageName) }
        }
        // 模块的定时更新服务已启动，后续结果由模块自行通知
        SystemUITool.Host.onIconRuleUpdateStarted(param = this) {
            iconRuleUpdateFallbackJob?.cancel()
            iconRuleUpdateFallbackJob = null
        }
    }

    /**
     * 系统主题或桌面图标样式变化后刷新通知图标
     *
     * 切换主题或图标样式只改变 Oplus 扩展配置 (`OplusExtraConfiguration`)，公开配置没有变化时
     * `android.app.ConfigurationController` 不会回调 SystemUI 的 onConfigurationChanged，已显示的通知不会重新获取桌面图标，
     * 所以在 `OplusCommonInjector.applyConfigurationToResourcesForResourcesManager` 收到的配置变化中判断
     * @param changes 本次配置变化的标志位
     */
    private fun refreshIconsIfThemeChanged(changes: Int) {
        if (changes and (THEME_CHANGED or UX_ICON_CONFIG_CHANGED) == 0) return
        if (ConfigData.isEnableModuleLog) YLog.debug("Theme or icon style changed, refreshing notification icons")
        // 此时进程资源还没有全部应用新配置，延迟到本次配置处理完成后再刷新
        delayedRun {
            refreshStatusBarIcons()
            refreshNotificationIcons()
        }
    }

    /**
     * 重新创建全部通知的状态栏、息屏等位置的图标
     *
     * 与系统 `IconManager.recalculateForImportantConversationChange` 的做法一致，逐个调用 `updateIcons`，
     * 它会清除已缓存的图标并重新调用 `getIconDescriptor`
     */
    private fun refreshEntryIcons() = runInSafe {
        val manager = iconManager ?: return@runInSafe
        val updateIcons = iconManagerUpdateIconsMethod?.copy()?.of(manager) ?: return@runInSafe
        val collection = iconManagerCollectionField?.copy()?.of(manager)?.getQuietly<Any>() ?: return@runInSafe
        collectionNotificationsMethod?.copy()?.of(collection)?.invokeQuietly<Collection<*>>()
            ?.forEach { entry -> runInSafe { updateIcons.invoke(entry, false) } }
    }

    /**
     * 热重载后通知控制器的构造方法不会再次执行，[notificationPresenter] 会一直为空直到下一个实例被创建
     *
     * 通知控制器在 attach 时会注册到面板的配置分发器，从其监听列表中找回已存在的实例
     * ColorOS 16 的 Oplus 依赖容器没有注册配置分发器，需从原生依赖容器取得通知面板布局控制器
     */
    private fun restoreNotificationPresenter() = runInSafe {
        if (notificationPresenter != null) return@runInSafe
        val presenterClass = (if (isNotificationPresenter) StatusBarNotificationPresenterClass else ViewConfigCoordinatorClass)
            ?: return@runInSafe
        val controllerClass = NotificationStackScrollLayoutControllerClass ?: return@runInSafe
        val listeners = DependencyClass?.resolve()?.optional(silent = true)
            ?.firstFieldOrNull { name = "sDependency" }?.getQuietly<Any>()
            ?.asResolver()?.optional(silent = true)?.firstMethodOrNull {
                name = "getDependencyInner"
                parameters(Any::class)
            }?.invoke<Any>(controllerClass)
            ?.asResolver()?.optional(silent = true)?.firstFieldOrNull { name = "mConfigurationController" }?.get<Any>()
            ?.asResolver()?.optional(silent = true)?.firstMethodOrNull { name = "getListeners" }?.invoke<List<*>>()
        notificationPresenter = listeners?.let { synchronized(it) { it.firstOrNull { e -> presenterClass.isInstance(e) } } }
        if (notificationPresenter == null) YLog.warn("Failed to restore notification presenter after reloaded")
    }

    /** 释放当前模块实例的宿主任务、监听和私有协程线程 */
    fun release() {
        wallpaperColorsListener?.let { (manager, listener) -> manager.removeOnColorsChangedListener(listener) }
        wallpaperColorsListener = null
        val job = if (iconRuleScopeDelegate.isInitialized()) iconRuleScope.coroutineContext.job else null
        fun cleanup() {
            legacyIconRuleUpdateJob = null
            IconRuleManagerTool.release()
            iconRuleUpdateFallbackJob = null
            notificationIconContainer = null
            notificationIconInstances.clear()
            notificationPlayerView = null
            notificationPresenter = null
            iconManager = null
            synchronized(appIconNotifications) { appIconNotifications.clear() }
            seedlingIconHandlers.clear()
            mediaSessionManager = null
            defaultNotifyPanelTintList = null
            globalContext = null
            isWallpaperColorListenerSetUp = false
            // 完成回调可能运行在调度线程上，另起普通线程关闭，避免阻塞主线程或等待自己退出
            if (job != null) thread(name = "ColorOSNotifyIcon-dispose") {
                // 只能关闭当前模块加载的协程副本，不能关闭宿主共用的运行时
                @OptIn(DelicateCoroutinesApi::class)
                if (classOf<Dispatchers>().classLoader === classOf<SystemUIHooker>().classLoader) Dispatchers.shutdown()
                else YLog.warn("Skipping coroutine shutdown: the runtime is shared with the host")
            }
        }
        if (job == null) cleanup() else {
            job.invokeOnCompletion { cleanup() }
            job.cancel()
        }
    }

    /**
     * 启动模块的定时更新服务，SystemUI 只能读取共享文件，获取资源需要交给模块进程
     *
     * 无法启动或超时未响应时提醒用户手动同步，legacy 运行时回退到 [legacyRefreshIconData]
     * @param context SystemUI 上下文
     */
    private fun requestIconRuleUpdate(context: Context) {
        if (isSharedCacheAvailable.not()) return legacyRefreshIconData(context, isNotifyResult = true)
        /** 提醒用户手动同步 */
        fun notifyManualUpdate() = runCatching {
            IconRuleManagerTool.notifyFetchResult(
                context, Anip.FetchResult(module.resources.getString(R.string.sync_cannot_start_module), Anip.FetchResult.Status.FAILED),
                module.resources
            )
        }.onFailure { YLog.error("Failed to notify icon resource update", it) }
        iconRuleUpdateFallbackJob?.cancel()
        runCatching {
            context.startForegroundService(Intent().apply {
                component = ComponentName(BuildConfigWrapper.APPLICATION_ID, classOf<IconRuleUpdateService>().name)
            })
        }.onFailure {
            YLog.error("Failed to start icon rule update service", it)
            notifyManualUpdate()
            return
        }
        iconRuleUpdateFallbackJob = iconRuleScope.launch {
            delay(ICON_RULE_UPDATE_TIMEOUT.milliseconds)
            YLog.warn("Icon rule update service did not respond")
            notifyManualUpdate()
        }
    }

    /**
     * 从模块共享文件重新装载 SystemUI 进程的 ANIP 快照，legacy 运行时回退到 [legacyRefreshIconData]
     * @param context SystemUI 上下文
     * @param requestedVersion 模块已获取的仓库版本，已生效时直接确认
     * @param result 装载完成回调
     */
    private fun refreshIconData(
        context: Context,
        requestedVersion: Pair<String, Long>? = null,
        result: (Boolean) -> Unit = {}
    ) {
        if (isSharedCacheAvailable.not()) return legacyRefreshIconData(context, requestedVersion, result = result)
        iconRuleScope.launch {
            if (requestedVersion != null && IconRuleManagerTool.hasSnapshotVersion(requestedVersion)) {
                result(true)
                return@launch
            }
            val previousVersion = IconRuleManagerTool.snapshotVersion
            runCatching {
                IconRuleManagerTool.reload(context)
                val isAvailable = IconRuleManagerTool.icons.isNotEmpty()
                if (isAvailable && previousVersion != IconRuleManagerTool.snapshotVersion) {
                    refreshStatusBarIcons()
                    refreshNotificationIcons()
                }
                result(isAvailable && (requestedVersion == null || IconRuleManagerTool.hasSnapshotVersion(requestedVersion)))
            }.onFailure {
                if (it is CancellationException) throw it
                YLog.error("Failed to reload ANIP icon resources", it)
                result(false)
            }
        }
    }

    /**
     * 回退：legacy 运行时没有模块共享文件，SystemUI 恢复自己的私有缓存并自行获取资源
     * @param context SystemUI 上下文
     * @param requestedVersion 模块已获取的仓库版本，已生效时直接确认
     * @param isNotifyResult 是否发送定时同步结果通知
     * @param result 更新完成回调
     */
    private fun legacyRefreshIconData(
        context: Context,
        requestedVersion: Pair<String, Long>? = null,
        isNotifyResult: Boolean = false,
        result: (Boolean) -> Unit = {}
    ) {
        if (isNotifyResult && legacyIconRuleUpdateJob?.isCompleted == false) return
        val job = iconRuleScope.launch {
            if (requestedVersion != null && IconRuleManagerTool.hasSnapshotVersion(requestedVersion)) {
                result(true)
                return@launch
            }
            if (isNotifyResult) IconRuleManagerTool.notifySyncing(context, module.resources)
            try {
                val previousVersion = IconRuleManagerTool.snapshotVersion
                val fetchResult = runCatching {
                    IconRuleManagerTool.reload(context)
                    IconRuleManagerTool.fetch(context, module.resources).also {
                        coroutineContext.ensureActive()
                        val isAvailable = IconRuleManagerTool.icons.isNotEmpty()
                        if (isAvailable && previousVersion != IconRuleManagerTool.snapshotVersion) {
                            refreshStatusBarIcons()
                            refreshNotificationIcons()
                        }
                        result(it.isOk && isAvailable &&
                            (requestedVersion == null || IconRuleManagerTool.hasSnapshotVersion(requestedVersion)))
                    }
                }.getOrElse {
                    if (it is CancellationException) throw it
                    YLog.error("Failed to refresh ANIP icon resources", it)
                    result(false)
                    Anip.FetchResult(it.message ?: "Failed to get ANIP icon resources", Anip.FetchResult.Status.FAILED)
                }
                if (isNotifyResult) runCatching { IconRuleManagerTool.notifyFetchResult(context, fetchResult, module.resources) }
                    .onFailure { YLog.error("Failed to notify icon resource update", it) }
            } finally {
                if (isNotifyResult) {
                    IconRuleManagerTool.dismissSyncing(context)
                    legacyIconRuleUpdateJob = null
                }
            }
        }
        if (isNotifyResult) legacyIconRuleUpdateJob = job
    }

    /** 获取媒体会话管理器 */
    fun getMediaSessionManager(context: Context): MediaSessionManager {
        if (mediaSessionManager == null) mediaSessionManager = context.getSystemService<MediaSessionManager>()
        return mediaSessionManager!!
    }

    /** 判断是否为媒体通知 */
    fun isMediaNotificationAOSP(notification: Notification?) =
        notification?.asResolver()?.optional()?.firstMethodOrNull { name = "isMediaNotification" }?.invoke<Boolean>() == true

    /** 通过媒体会话和 AOSP 方法判断是否为媒体通知 */
    fun isMediaNotification(context: Context, notification: Notification, packageName: String): Boolean {
        if (isMediaNotificationAOSP(notification)) return true

        val mediaSessionManager: MediaSessionManager = getMediaSessionManager(context)

        @Suppress("DEPRECATION")
        for (mediaController in mediaSessionManager.getActiveSessions(null))
            if (packageName == mediaController.getPackageName() && notification.contentView != null)
                return true

        return false
    }

    /**
     * 刷新缓存数据
     * @param isRefreshCacheOnly 仅刷新缓存不刷新图标和通知改变 - 默认：否
     * @param isRefreshNotificationPanelOnly 仅刷新通知面板 - 默认：否
     * @return [Boolean] 是否成功
     */
    private fun recachingPrefs(isRefreshCacheOnly: Boolean = false, isRefreshNotificationPanelOnly: Boolean = false): Boolean {
        // 必要的延迟防止 Sp 存储不刷新
        SystemClock.sleep(300)
        // 获取可读写状态
        return preferences.isAvailable.also {
            isUsingCachingMethod = true
            if (isRefreshCacheOnly) return@also
            if (isRefreshNotificationPanelOnly.not()) refreshStatusBarIcons()
            refreshNotificationIcons()
            refreshMediaIcons()
        }
    }

    override fun onHook() {
        ConfigData.init(instance = this)
        // SystemUI 只读取模块写入的 ANIP 共享文件
        if (isSharedCacheAvailable) IconRuleManagerTool.attachHost(sharedFiles)
        // 注册生命周期
        registerLifecycle()
        installThemeUpdates()
        installNotificationFilters()
        installNativeIconPolicies()
        installStatusBarBindings()
        installHostReferences()
        installNotificationBackgrounds()
        installLegacyMediaPanel()
        installNotificationSources()
        installSeedlingBindings()
        installMediaBindings()
        installLockscreenAndAodBindings()
        if (isNewNotification) {
            installNotificationBindings()
            installGroupBindings()
        } else {
            installLegacyStatusBarBindings()
            installLegacyNotificationBindings()
        }
    }

    private fun installThemeUpdates() {
        // 系统主题或桌面图标样式变化后刷新通知图标
        OplusCommonInjectorClass?.resolve()?.optional()?.firstMethodOrNull {
            name = "applyConfigurationToResourcesForResourcesManager"
            parameters(Configuration::class, Int::class)
        }?.hook()?.after { refreshIconsIfThemeChanged(lastArg().get<Int>() ?: 0) }
    }

    private fun installNotificationFilters() {
        // 移除开发者警告通知
        SystemPromptControllerClass?.resolve()?.optional()?.firstMethodOrNull {
            name = "updateDeveloperMode"
        }?.hook()?.before {
            // 是否移除
            if (ConfigData.isEnableRemoveDevNotify) result = null
        }
        // 移除充电完成通知
        OplusPowerNotificationWarningsClass?.resolve()?.optional()?.firstMethodOrNull {
            name = "showChargeErrorDialog"
            parameters(Int::class)
        }?.hook()?.before {
            // 是否移除
            if (firstArg().get<Int>() == 7 && ConfigData.isEnableRemoveChangeCompleteNotify) result = null
        }
        // 移除免打扰通知
        DndAlertHelperClass?.resolve()?.optional(silent = true)?.apply {
            firstMethodOrNull {
                name { it.lowercase() == "sendnotificationwithendtime" }
                parameters(Long::class)
            }?.hook()?.before {
                // 是否移除
                if (ConfigData.isEnableRemoveDndAlertNotify) result = null
            }
            firstMethodOrNull {
                name = "operateNotification"
                parameters(Long::class, Int::class, Boolean::class)
            }?.hook()?.before {
                // 是否移除
                if (ConfigData.isEnableRemoveDndAlertNotify) result = null
            }
        }
    }

    private fun installNativeIconPolicies() {
        // 拦截 ColorOS 使用应用图标判断
        OplusNotificationSmallIconUtilClass?.resolve()?.optional()?.apply {
            firstMethodOrNull {
                name = "useAppIconForSmallIcon"
                parameters(Notification::class)
            }?.hook()?.intercept {
                if (ConfigData.isEnableMediaNotifyIcon.not() && isMediaNotificationAOSP(firstArg().get<Notification>()))
                    callOriginal()
                else false
            }
        }
        // 修复并替换 ColorOS 以及原生灰度图标色彩判断
        NotificationUtilsClass?.resolve()?.optional(silent = true)?.apply {
            firstMethodOrNull {
                name = "isGrayscale"
                parameters { it.size == 2 && it[0] == classOf<ImageView>() && it[1] == ContrastColorUtilClass }
            }?.hook()?.intercept { firstArg().get<ImageView>()?.let { isGrayscaleIcon(it.context, it.drawable) } ?: callOriginal() }
            firstMethodOrNull {
                name = "isGrayscaleOplus"
                parameters(ImageView::class, OplusContrastColorUtilClass ?: VagueType)
            }?.hook()?.intercept { firstArg().get<ImageView>()?.let { isGrayscaleIcon(it.context, it.drawable) } ?: callOriginal() }
        }
    }

    private fun installStatusBarBindings() {
        // 替换状态栏图标
        IconManagerClass?.resolve()?.optional()?.firstMethodOrNull {
            name = "getIconDescriptor"
            parameters { it.size == 2 && it[0] == NotificationEntryClass && it[1] == classOf<Boolean>() }
        }?.hook()?.after {
            iconManager = instance
            iconBuilderContextField?.copy()
                ?.of(iconManagerBuilderField?.copy()?.of(instance)?.get())
                ?.getQuietly<Context>()?.also { context ->
                    notificationEntrySbnMethod?.copy()?.of(firstArg().get())?.invokeQuietly<StatusBarNotification>()?.also { nf ->
                        nf.notification.smallIcon.loadDrawable(context)?.also { iconDrawable ->
                            compatStatusIcon(
                                context = context,
                                nf = nf,
                                isGrayscaleIcon = isGrayscaleIcon(context, iconDrawable),
                                packageName = nf.packageName,
                                drawable = iconDrawable
                            ).also { pair ->
                                if (pair.second) statusBarIconField?.copy()?.of(result)?.set(Icon.createWithBitmap(statusIconBitmapOf(context, pair.first)))
                            }
                        }
                    }
                }
        }
        // 得到状态栏图标实例
        StatusBarIconViewClass?.resolve()?.optional()?.firstMethodOrNull {
            name = "setNotification"
            parameters(StatusBarNotification::class)
        }?.hook()?.after {
            // 注册壁纸颜色监听
            if (firstArg().get() != null) instance<ImageView>().also { registerWallpaperColorChanged(it) }
        }
    }

    private fun installHostReferences() {
        // 注入通知控制器实例
        if (isNotificationPresenter)
            StatusBarNotificationPresenterClass?.resolve()?.optional()?.constructor {}?.hookAll()?.after { notificationPresenter = instance }
        else
            ViewConfigCoordinatorClass?.resolve()?.optional()?.constructor {}?.hookAll()?.after { notificationPresenter = instance }
    }

    private fun installNotificationBackgrounds() {
        // 替换通知面板背景 - 新版本
        if (!isOldNotificationBackground)
            OplusNotificationBackgroundViewClass?.resolve()?.optional()?.apply {
                firstMethodOrNull {
                    name { it == "drawRegionBlur" || it == "draw" }
                    parameterCount = 2
                    superclass()
                }?.hook()?.before { modifyNotifyPanelAlpha(instance(), lastArg().get<Drawable>()) }
            }
        // 替换通知面板背景 - 旧版本
        if (isOldNotificationBackground)
            NotificationBackgroundViewClass?.resolve()?.optional(silent = true)?.apply {
                firstMethodOrNull {
                    name = "draw"
                    parameterCount = 2
                }?.hook()?.before { modifyNotifyPanelAlpha(instance(), lastArg().get<Drawable>()) }
                firstMethodOrNull {
                    name = "drawCustom"
                    parameterCount = 2
                }?.hook()?.before { modifyNotifyPanelAlpha(instance(), lastArg().get<Drawable>()) }
            }
        // 替换通知面板背景 - 避免折叠展开通知二次修改通知面板背景
        ExpandableNotificationRowClass?.resolve()?.optional()?.apply {
            firstMethodOrNull {
                name = "updateBackgroundForGroupState"
                emptyParameters()
            }?.hook()?.before {
                if (ConfigData.isEnableNotifyPanelAlpha)
                    firstFieldOrNull { name = "mShowGroupBackgroundWhenExpanded" }?.of(instance)?.set(true)
            }
        }
    }

    private fun installLegacyMediaPanel() {
        // 替换媒体通知面板背景 - 设置媒体通知自动展开
        OplusMediaControlPanelClass?.resolve()?.optional()?.apply {
            firstMethodOrNull {
                name = "bind"
                parameterCount = 2
            }?.hook()?.after {
                // 得到当前实例
                val holder = OplusMediaControlPanelClass?.resolve()?.optional()?.firstFieldOrNull {
                    name = "mViewHolder"
                    superclass()
                }?.of(instance)?.get()
                // 记录媒体通知 [View]
                notificationPlayerView = PlayerViewHolderClass?.resolve()?.optional()?.firstMethodOrNull {
                    name = "getPlayer"
                    emptyParameters()
                }?.of(holder)?.invokeQuietly<View>()
                // 设置背景着色
                modifyNotifyPanelAlpha(notificationPlayerView, isTint = true)
                // 当前是否正在播放
                val isPlaying = MediaDataClass?.resolve()?.optional()?.firstMethodOrNull {
                    name = "isPlaying"
                    emptyParameters()
                }?.of(firstArg().get())?.invokeQuietly<Boolean>() ?: false

                // 当前通知是否展开
                val isExpanded = OplusMediaViewControllerClass?.resolve()?.optional()?.firstMethodOrNull {
                    name = "getExpanded"
                    emptyParameters()
                }?.of(firstFieldOrNull { name = "mOplusMediaViewController" }?.of(instance)?.get())?.invokeQuietly<Boolean>() ?: false
                // 符合条件后执行
                if (ConfigData.isEnableNotifyMediaPanelAutoExp.not() || isExpanded || isPlaying.not()) return@after
                // 模拟手动展开通知
                BasePlayViewHolderClass?.resolve()?.optional()?.firstMethodOrNull {
                    name = "getExpandButton"
                    emptyParameters()
                }?.of(holder)?.invokeQuietly<View>()?.performClick()
            }
        }
    }

    private fun installNotificationSources() {
        // 跟随通知实体保存原始通知，避免媒体后台加载时访问只允许主线程读取的通知集合
        NotificationEntryClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "setSbn"
            parameters(StatusBarNotification::class)
        }?.hook()?.after {
            firstArg().get<StatusBarNotification>()?.also { nf ->
                synchronized(appIconNotifications) { appIconNotifications[instance] = nf }
            }
        }
    }

    private fun installSeedlingBindings() {
        // 流体云插件内部独立解析通知图标，需要在插件的 ClassLoader 中安装 Hook
        SeedlingPluginManagerClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "onPluginConnected"
            parameterCount = 2
        }?.hook()?.before { hookSeedlingIcons(firstArg().get(), lastArg().get<Context>()) }
    }

    private fun installMediaBindings() {
        // 独立播放器在后台取得图标后才切回主线程，替换加载结果以保留系统取消任务和绑定流程
        QsMediaViewHolderClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = $$"access$getAppIcon"
            parameterCount = 3
        }?.hook {
            after {
                // 挂起标记必须原样返回，只有图标加载与系统缓存更新完成后才替换结果
                if (ConfigData.isEnableMediaNotifyIcon.not() || result !is Drawable) return@after
                val holder = firstArg().get() ?: return@after
                val resolver = holder.asResolver().optional()
                val data = resolver.firstMethodOrNull { name = "getMediaData"; emptyParameters() }?.invoke()
                    ?.asResolver()?.optional(silent = true) ?: return@after
                val packageName = arg(1).get<String>()
                    ?: data.firstMethodOrNull { name = "getPackageName" }?.invoke<String>() ?: return@after
                val key = data.firstMethodOrNull { name = "getNotificationKey" }?.invoke<String>()
                val userId = data.firstMethodOrNull { name = "getUserId" }?.invoke<Int>()
                val context = resolver.firstFieldOrNull { name = "itemView"; superclass() }?.get<View>()?.context ?: return@after
                val nf = notificationOfAppIcon(packageName, key, userId)
                val smallIcon = (nf?.notification?.smallIcon
                    ?: data.firstMethodOrNull { name = "getAppIcon" }?.invoke<Icon>())?.loadDrawable(context)
                compatAppIconDrawable(context, packageName, smallIcon, NotificationIconTool.headerIconSizeOf(context), nf?.notification?.color ?: 0)
                    ?.also { result = it }
            }
        }
        // 替换通知媒体面板右上角的应用图标，跟随系统异步加载后的主线程绑定
        listOfNotNull(MediaPanelIconBinderClass, LegacyMediaPanelIconBinderClass).forEach { binderClass ->
            binderClass.resolve().optional(silent = true).apply {
                // 内部协程的编号随版本变化，只处理实际持有待写入图标的协程
                if (firstFieldOrNull { name = $$"$srcIcon" } == null) return@forEach
                firstMethodOrNull {
                    name = "invokeSuspend"
                    parameterCount = 1
                }?.hook()?.before { compatMediaPanelIcon(instance) }
            }
        }
        // 替换媒体流体云卡片的应用图标 - 两个版本使用不同的方法名
        MediaFileUtilClass?.resolve()?.optional(silent = true)?.apply {
            // ColorOS 17 的后台媒体数据直接接收 Icon，不经过 URI 加载入口
            firstMethodOrNull {
                name = "loadAppIconToIcon"
                parameterCount = 2
            }?.hook()?.intercept {
                if (ConfigData.isEnableMediaNotifyIcon.not()) return@intercept callOriginal()
                val context = globalContext ?: return@intercept callOriginal()
                val packageName = firstArg().get<String>() ?: return@intercept callOriginal()
                val userId = lastArg().get<Int>()
                val nf = notificationOfAppIcon(packageName, userId = userId)
                val sizePx = NotificationIconTool.headerIconSizeOf(context)
                val drawable = compatAppIconDrawable(
                    context, packageName, nf?.notification?.smallIcon?.loadDrawable(context),
                    sizePx, nf?.notification?.color ?: 0
                ) ?: return@intercept callOriginal()
                Icon.createWithBitmap(drawable.toBitmap(sizePx, sizePx))
            }
            listOf("loadAppIcon", "loadAppIconToUri").forEach { methodName ->
                firstMethodOrNull {
                    name = methodName
                    parameterCount = 2
                }?.hook()?.intercept {
                    compatMediaAppIcon(firstArg().get<Context>() ?: return@intercept callOriginal(), lastArg().get()) ?: callOriginal()
                }
            }
        }
        // Spotify 的专用加载器使用字符串资源，同样可以交给模板 URI
        SpotifyAppIconLoaderClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "load"
            parameterCount = 1
            returnType = String::class
        }?.hook()?.intercept {
            val context = globalContext ?: return@intercept callOriginal()
            compatMediaAppIcon(context, firstArg().get())?.toString() ?: callOriginal()
        }
    }

    private fun installLockscreenAndAodBindings() {
        // 替换锁屏岛收起状态的图标，数据同时由息屏使用
        LockScreenNotificationIconDataClass?.resolve()?.optional(silent = true)?.constructor {
            parameterCount = 4
        }?.hookAll()?.before {
            val context = globalContext ?: return@before
            val packageName = arg(1).get<String>() ?: return@before
            val nf = notificationOfAppIcon(packageName, firstArg().get<String>())
            // 系统传入的 Drawable 可能已是应用图标，只对原始通知 smallIcon 判断单色
            val smallIcon = nf?.notification?.smallIcon?.loadDrawable(context)
            compatAppIconDrawable(context, packageName, smallIcon, capsuleIconSizeOf(context), nf?.notification?.color ?: 0)
                ?.also { arg(2).set(NotificationIconTool.LockScreenIconDrawable(arg(2).get<Drawable>(), it)) }
        }

        // 替换通知头像右下角的应用图标角标 - ColorOS 16+
        OplusNotificationHeaderViewWrapperExImpClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "applyExpandedCanvasIconWithBadge"
            parameterCount = 4
        }?.hook()?.before { compatHeaderBadge(instance, firstArg().get<Drawable>()) }
        // 替换息屏时钟布局的通知图标 - ColorOS 16+
        AodNotificationLayoutClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "updateNotificationView"
            parameters(StatusBarNotification::class)
        }?.hook()?.intercept {
            val nf = firstArg().get<StatusBarNotification>()
            val bitmap = nf?.let { compatAodBitmap(globalContext ?: instance<View>().context, it) }
            // 系统直接读取通知的小图标，这里只在方法执行期间临时替换，执行完立刻还原
            val field = nf?.notification?.asResolver()?.optional(silent = true)?.firstFieldOrNull { name = "mSmallIcon" }
            if (nf == null || bitmap == null || field == null) return@intercept callOriginal()
            val original = nf.notification.smallIcon
            field.set(Icon.createWithBitmap(bitmap))
            try {
                callOriginal()
            } finally {
                field.set(original)
            }
        }
        // 替换息屏通知图标 - ColorOS 16+
        AodPluginCallImplClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "updateNotificationIconData"
            emptyParameters()
        }?.hook()?.intercept { compatAodIconData { callOriginal() } }
        // 替换全屏应用通知轻反馈图标 - ColorOS 16+
        FullScreenBannerHelperClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "buildNotification"
            parameterCount = if (isUpperOfColorOS17) 2 else 3
        }?.hook()?.after { compatBannerBuilder(firstArg().get<Context>(), arg(1).get(), result) }
        // 替换锁屏岛 (锁屏胶囊) 图标 - ColorOS 16+
        CapsuleNotificationIconDataClass?.resolve()?.optional(silent = true)?.constructor {
            parameterCount = 8
        }?.hookAll()?.before {
            // 排除带默认参数的合成构造方法
            if (args[7] !is Boolean) return@before
            compatCapsuleIcon(args)?.also { arg(2).set(it) }
        }
    }

    private fun installNotificationBindings() {
        NotificationConversationTemplateViewWrapperClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "onContentUpdated"
            parameterCount = 1
        }?.hook { after { compatConversationIcon(instance) } }
        // 阻止颜色覆盖
        OplusNotificationGroupExtImplClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "updateExpandIconColorFilter"
            parameterCount = 1
        }?.hook()?.intercept()
        // 动态处理通知展开
        ExpandableNotificationRowClass?.resolve()?.optional()?.apply {
            firstMethodOrNull {
                name = "onExpansionChanged"
                parameterCount = 2
            }?.hook()?.before {
                rowChildrenContainerField?.copy()
                    ?.of(instance)?.getQuietly()?.let {
                        groupCurrentHeaderField?.copy()?.of(it)?.get()
                    }.also { header ->
                        header?.asResolver()?.optional()?.firstFieldOrNull { name = "mIcon" }?.get<ImageView>()?.apply {
                            notificationRowEntryMethod?.copy()
                                ?.of(instance)?.invokeQuietly()?.let {
                                    notificationEntrySbnMethod?.copy()?.of(it)?.invoke<StatusBarNotification>()
                                }.also { nf ->
                                    nf?.notification?.also {
                                        if (!isMediaNotification(context, it, context.packageName))
                                            it.smallIcon.loadDrawable(context)?.also { iconDrawable ->
                                                compatNotifyIcon(
                                                    context = context,
                                                    nf = nf,
                                                    isGrayscaleIcon = isGrayscaleIcon(context, iconDrawable),
                                                    packageName = context.packageName,
                                                    drawable = iconDrawable,
                                                    iconColor = it.color,
                                                    iconView = this
                                                )
                                            }
                                    }
                                }
                        }
                    }
            }
        }
        // 替换通知图标和样式
        OplusNotificationHeaderViewWrapperExImpClass?.resolve()?.optional()?.apply {
            firstMethodOrNull {
                name = "proxyOnContentUpdated"
                parameterCount = 1
            }?.hook()?.after { styleHeaderIcon(instance) }
            firstMethodOrNull {
                name = "updateIconColor"
                emptyParameters()
            }?.hook {
                before { if (moduleStyledIcons[headerIconOf(instance)] == true && isHeaderBadgeComposite(instance).not()) result = false }
                after { headerIconOf(instance)?.let { styleHeaderIcon(instance) } }
            }
            firstMethodOrNull {
                name = "updateIconRoundness"
                parameterCount = 1
            }?.hook {
                before {
                    if (moduleStyledIcons[headerIconOf(instance)] == true && isHeaderBadgeComposite(instance).not()) {
                        if (isUpperOfColorOS17)
                            headerHideBadgeMethod?.copy()?.of(instance)?.invokeQuietly()
                        result = null
                    }
                }
                after { headerIconOf(instance)?.let { styleHeaderIcon(instance) } }
                // after { headerIconOf(instance)?.let { if (!moduleStyledIcons.containsKey(it)) styleHeaderIcon(instance) } }
            }
        }
    }

    private fun installGroupBindings() {
        // ColorOS 16 首次绑定会异步回写原图标，直接接管组包装器的加载入口，避免覆盖模块样式
        OplusNotificationGroupTemplateWrapperClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "initIcon"
            emptyParameters()
        }?.hook()?.before {
            val nf = statusBarNotificationOf(instance) ?: return@before
            if (nf.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0) return@before
            val iconView = notificationWrapperIconField?.copy()?.of(instance)?.get<ImageView>() ?: return@before
            val drawable = nf.notification.smallIcon?.loadDrawable(iconView.context) ?: return@before
            result = null
            compatNotifyIcon(iconView.context, nf, isGrayscaleIcon(iconView.context, drawable), nf.packageName, drawable, nf.notification.color, iconView)
        }
        if (OplusNotificationGroupTemplateWrapperClass != null) {
            // 16 的子通知内容更新不会重新加载折叠组图标，在绑定结束后同步所属组
            NotificationHeaderViewWrapperClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
                name = "onContentUpdated"
                parameterCount = 1
            }?.hook()?.after {
                val row = firstArg().get<Any>() ?: return@after
                val parent = rowParentMethod?.copy()?.of(row)?.invoke<Any>() ?: row
                val container = rowChildrenContainerMethod?.copy()?.of(parent)?.invoke<Any>()
                updateLegacyGroupIcons(container)
            }
            // 16 的增删入口只更新展开按钮位置，需要同时更新两个组头的图标
            OplusNotificationGroupExtImplClass?.resolve()?.optional(silent = true)?.method {
                name { it == "onNotificationAdd" || it == "onNotificationRemoved" || it == "recreateOplusNotificationHeader" }
            }?.hookAll()?.after { updateLegacyGroupIcons(firstArg().get()) }
        }

        // ColorOS 16 在后台加载后写图标，完成回调在图标与胶囊颜色写入后执行
        // 保留系统的胶囊颜色和回调，只在完成后更新这个视图，不改写管理器缓存
        GroupIconManagerClass?.resolve()?.optional(silent = true)?.method {
            name = "initEntryIconDrawable"
        }?.hookAll()?.before {
            val entry = firstArg().get<Any>() ?: return@before
            val nf = statusBarNotificationOfEntry(entry) ?: return@before
            if (nf.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0) return@before
            val iconView = arg(1).get<ImageView>() ?: return@before
            val callback = lastArg().get() ?: return@before
            // 模块的 Kotlin 回调不能直接传给宿主，使用宿主参数类型创建代理；空回调保持不变
            val callbackType = method.parameterTypes.last()
            lastArg().set(Proxy.newProxyInstance(callbackType.classLoader, arrayOf(callbackType)) { _, callbackMethod, callbackArgs ->
                val callbackResult = try {
                    callbackMethod.invoke(callback, *callbackArgs.orEmpty())
                } catch (e: InvocationTargetException) {
                    throw e.targetException
                }
                if (callbackMethod.name == "invoke") compatGroupIcon(entry, iconView)
                callbackResult
            })
        }
        // ColorOS 17 只在 initIcon 中更新胶囊颜色，真正显示的是独立的 oplusIcon
        OplusNotificationGroupExtImplClass?.resolve()?.optional(silent = true)?.firstMethodOrNull {
            name = "initIcon"
            parameterCount = 1
        }?.hook()?.after {
            val container = firstArg().get<Any>() ?: return@after
            val wrapper = groupHeaderMethod?.copy()?.of(container)?.invokeQuietly<Any>() ?: return@after
            val row = notificationWrapperRowField?.copy()?.of(wrapper)?.getQuietly<Any>() ?: return@after
            val entry = notificationRowEntryMethod?.copy()?.of(row)?.invokeQuietly<Any>()
            val iconView = groupIconField?.copy()?.of(instance)?.getQuietly<ImageView>()
            compatGroupIcon(entry, iconView)
        }
    }

    private fun installLegacyStatusBarBindings() {
        // 注入状态栏通知图标容器实例
        OplusNotificationIconAreaControllerClass?.resolve()?.optional()?.apply {
            var way = 0
            (firstMethodOrNull {
                name = "updateIconsForLayout"
                parameterCount = 10
            } ?: firstMethodOrNull {
                // ColorOS 14
                name = "updateIconsForLayout"
                parameterCount = 5
            } ?: firstMethodOrNull {
                name = "updateIconsForLayout"
                parameterCount = 1
            }?.apply { way = 1 }
                ?: firstMethodOrNull {
                    name = "updateIconsForLayout"
                }?.apply { way = 2 })?.hook()?.after {
                when (way) {
                    2 -> notificationIconContainer = OplusNotificationIconAreaControllerClass?.resolve()?.optional()
                        ?.firstMethodOrNull { name = "getNotificationIcons" }
                        ?.of(instance)?.invoke<ViewGroup>()
                    1 -> {
                        notificationIconInstances.clear()
                        firstFieldOrNull { name = "mLastToShow" }?.of(instance)?.get<List<View>>()
                            ?.takeIf { it.isNotEmpty() }?.forEach { notificationIconInstances.add(it) }
                    }
                    else -> notificationIconContainer = arg(index = 1).get<ViewGroup>()
                }
            }
        }
        // 注入状态栏通知图标容器实例
        (LegacyNotificationIconAreaControllerImpl ?: NotificationIconAreaControllerClass)
            ?.resolve()?.optional()?.apply {
                firstMethodOrNull {
                    name = "updateIconsForLayout"
                    parameterCount = 8
                }?.hook()?.after {
                    notificationIconContainer = arg(index = 1).get<ViewGroup>()
                }
            }
    }

    private fun installLegacyNotificationBindings() {
        // 替换通知图标和样式
        NotificationHeaderViewWrapperClass?.resolve()?.optional()?.apply {
            method {
                name { it == "updateExpandability" || it == "setExpanded" }
            }.hookAll().before {
                notificationWrapperIconField?.copy()?.of(instance)?.get<ImageView>()?.apply {
                    notificationRowEntryMethod?.copy()
                        ?.of(notificationWrapperRowField?.copy()?.of(instance)?.get())?.invokeQuietly()?.let {
                            notificationEntrySbnMethod?.copy()?.of(it)?.invoke<StatusBarNotification>()
                        }.also { nf ->
                            nf?.notification?.also {
                                if (!isMediaNotification(context, it, context.packageName))
                                    it.smallIcon.loadDrawable(context)?.also { iconDrawable ->
                                        compatNotifyIcon(
                                            context = context,
                                            nf = nf,
                                            isGrayscaleIcon = isGrayscaleIcon(context, iconDrawable),
                                            packageName = context.packageName,
                                            drawable = iconDrawable,
                                            iconColor = it.color,
                                            iconView = this
                                        )
                                    }
                            }
                        }
                }
            }
            method {
                name { it == "resolveHeaderViews" || it == "onContentUpdated" }
            }.hookAll().after {
                notificationWrapperIconField?.copy()?.of(instance)?.get<ImageView>()?.apply {
                    notificationRowEntryMethod?.copy()
                        ?.of(notificationWrapperRowField?.copy()?.of(instance)?.get())?.invokeQuietly()?.let {
                            notificationEntrySbnMethod?.copy()?.of(it)?.invoke<StatusBarNotification>()
                        }.also { nf ->
                            nf?.notification?.also {
                                it.smallIcon.loadDrawable(context)?.also { iconDrawable ->
                                    // 执行替换
                                    fun doParse() {
                                        compatNotifyIcon(
                                            context = context,
                                            nf = nf,
                                            isGrayscaleIcon = isGrayscaleIcon(context, iconDrawable),
                                            packageName = context.packageName,
                                            drawable = iconDrawable,
                                            iconColor = it.color,
                                            iconView = this
                                        )
                                    }
                                    doParse()
                                    // 延迟重新设置防止部分机型的系统重新设置图标出现图标着色后黑白块问题
                                    delayedRun(ms = 1500) { doParse() }
                                }
                            }
                        }
                }
            }
        }
    }
}