# Run from the checkout root. Complements tap-through tests on the supported phone.
$ErrorActionPreference = 'Stop'
$root = 'TMessagesProj/src/main'
$ui = "$root/java/org/telegram/ui"
$settings = Get-Content -Raw "$ui/ProfileActivity.java"
$theme = Get-Content -Raw "$ui/ThemeActivity.java"
$privacy = Get-Content -Raw "$ui/PrivacySettingsActivity.java"
# The tab title and click handler alone cannot redirect a gesture. Both paths use the pager factory.
$tabs = Get-Content -Raw "$ui/MainTabsActivity.java"
$factoryStart = $tabs.IndexOf('protected BaseFragment createBaseFragmentAt(')
$factoryEnd = $tabs.IndexOf('return new NewsActivity();', $factoryStart)
if ($factoryEnd -le $factoryStart) {throw 'Check the stock News route after upstream changes.'}
$factory = $tabs.Substring($factoryStart, $factoryEnd - $factoryStart)
if ($factory -notmatch '(?s)leftShortcut == 1.+?return new org\.telegram\.ui\.ygram\.SavedMessagesTab\(' -or
    $factory -notmatch '(?s)leftShortcut == 2.+?return new org\.telegram\.ui\.ygram\.StarredMessagesActivity\.Tab\(' -or
    $factory -notmatch '(?s)leftShortcut == 3.+?return new org\.telegram\.ui\.ygram\.ActivityFeed\(true\)' -or
    $tabs.Contains('index == INDEX_NEWS && leftShortcut != 0')) {
    throw 'Saved, Starred and Activity must resolve in the pager, including on swipes.'
}
$reveal = Get-Content -Raw "$ui/ygram/AccountReveal.java"
if (!$tabs.Contains('AccountReveal.run(activity, tabs[INDEX_PROFILE]') -or
    !$reveal.Contains('getWindow().getDecorView()') -or !$reveal.Contains('coverRadius(x, y, width, height)') -or
    !$reveal.Contains('FLAG_SECURE') -or !$reveal.Contains('getOverlay().remove(') -or
    $tabs -notmatch 'tabsView.circularProfile && !callsTabShown' -or
    $theme -match 'classicRow' -or
    $settings -notmatch 'YGramGlass\).*"glassRow".*THEME_TYPE_THEMES_BROWSER') {
    throw 'Check account transition bounds, detached Profile and the Themes destination.'
}
# Telegram's ItemOptions takes and clears the view listener on long press. Profile needs
# its own dispatch while still delegating unclaimed events to the original tab.
$glassTab = Get-Content -Raw "$ui/Components/glass/GlassTabView.java"
$swipe = Get-Content -Raw "$ui/ygram/ProfileAccountSwipe.java"
$pager = Get-Content -Raw "$ui/ViewPagerActivity.java"
$stars = Get-Content -Raw "$ui/ygram/StarredMessagesActivity.java"
if ($glassTab -notmatch '(?s)class ProfileTab extends GlassTabView.+?dispatchTouchEvent\(.+?swipe\.onProfileTouch\(this, event\).+?super\.dispatchTouchEvent\(event\)' -or
    !$glassTab.Contains('new ProfileTab(context,') -or $swipe.Contains('tab.setOnTouchListener(') -or
    !$tabs.Contains('R.string.MainTabsProfile, accountSwipe)')) {
    throw 'Profile swipe must remain attached on first launch and after the account menu closes.'
}
if ($tabs.Contains('shortcutBarFactor') -or $tabs.Contains('getPageBottomInset(') -or
    $pager.Contains('getPageBottomInset(') -or $tabs.Contains('alpha *= 1f - viewPager.getPositionVisibility(positionNewsOrContacts())') -or
    !$stars.Contains('R.string.YGramNothingStarred') -or !$stars.Contains('R.string.YGramEmptyCategory')) {
    throw 'Keep the tab bar above both shortcuts and show an explicit empty Starred state.'
}
# Both scrolling pages supply their own backdrop. Only the lists reserve clearance.
$saved = Get-Content -Raw "$ui/ygram/SavedMessagesTab.java"
$media = Get-Content -Raw "$ui/Components/MediaActivity.java"
if ($factory.Contains('new ChatActivity(') -or $saved.Contains('ChatActivityEnterView') -or
    !$saved.Contains('getBaseSimpleGlass().getGlassSource()') -or
    !$saved.Contains('getBaseSimpleGlass().getFrostedGlassSource()') -or
    !$media.Contains('SavedMessagesTab ? dp(DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS)') -or
    !$saved.Contains('extends MediaActivity') -or !$saved.Contains('SharedMediaLayout.TAB_SAVED_DIALOGS') -or
    !$saved.Contains('getClientUserId()') -or !$saved.Contains('sharedMediaPreloader.removeDelegate(this)')) {
    throw 'Check the embedded Saved reader, self-chat route, privacy and footer clearance.'
}
$menu = Get-Content -Raw "$ui/SettingsActivity.java"
# Keep prototype widgets out of production. Only the shared style renderer should be active.
if ((Test-Path "$ui/ygram/MaterialControls.java") -or $theme -match 'useSettingsStyle|YGramMaterial' -or
    $settings -match 'YGramMaterial') {
    throw 'Material prototype found in the baseline build.'
}
$shortcut = Get-Content -Raw "$ui/ygram/ShortcutSheet.java"
$restart = Get-Content -Raw "$ui/ygram/RestartPrompt.java"
if (!$menu.Contains('R.drawable.msg_reset, context.getString(R.string.YGramRestart)') -or
    !$menu.Contains('RestartPrompt.show(SettingsActivity.this') -or
    !$restart.Contains('Intent.makeRestartActivityTask(') -or
    !$restart.Contains('setNegativeButton(') -or !$restart.Contains('setPositiveButton(') -or
    !$theme.Contains('ShortcutSheet.current(') -or !$theme.Contains('ShortcutSheet.show(') -or
    !$shortcut.Contains('if (choice < 0 || choice == selected()') -or
    !$shortcut.Contains('RestartPrompt.show(') -or !$shortcut.Contains('edit().putInt(KEY, choice)') -or
    !$theme.Contains('RestartPrompt.show(this, R.string.YGramCircle,') -or
    !$theme.Contains('RestartPrompt.show(this, R.string.YGramGlass,')) {
    throw 'Check the manual restart action and the shortcut, Profile and Glass confirmation paths.'
}
$library = Get-Content -Raw "$ui/ygram/MediaListFragment.java"
if ($stars -notmatch 'class Tab extends StarredMessagesActivity' -or
    !$stars.Contains('extends MediaListFragment') -or !$library.Contains('implements MainTabsActivity.TabFragmentDelegate') -or
    !$library.Contains('SharedMediaLayout.attachMediaTabs') -or !$library.Contains('SharedMediaLayout.styleMediaTabs') -or
    !$stars.Contains('StarRef.filter(') -or !$stars.Contains('row.getCheckView().setChecked(checked, false)') -or
    !$stars.Contains('AlertsCreator.createSingleChoiceDialog') -or
    !$library.Contains('getBaseSimpleGlass().getGlassSource()') -or
    !$library.Contains('getBaseSimpleGlass().getFrostedGlassSource()') -or
    $library -notmatch '(?s)BaseFragmentSimpleGlass\.setListViewParams\(list,[^;]+DialogsActivity\.MAIN_TABS_HEIGHT_WITH_MARGINS') {
    throw 'Check the Starred list backdrop, native footer fade and last-row clearance.'
}
$export = Get-Content -Raw "$ui/ygram/ChatExport.java"
$manifest = Get-Content -Raw "$root/AndroidManifest.xml"
$chat = Get-Content -Raw "$ui/ChatActivity.java"
$users = Get-Content -Raw "$ui/ChatUsersActivity.java"
$preview = Get-Content -Raw "$ui/ContentPreviewViewer.java"
$keyboard = Get-Content -Raw "$ui/Components/EmojiView.java"
$composer = Get-Content -Raw "$ui/Components/ChatActivityEnterView.java"
$gif = Get-Content -Raw "$ui/ygram/GifSticker.java"
$pack = Get-Content -Raw "$ui/ygram/wa/PackExport.java"
$picker = Get-Content -Raw "$ui/ygram/StickerPackPicker.java"
$cell = Get-Content -Raw "$ui/Cells/ChatMessageCell.java"
# A full preview resolves a URL in ChatActivity. Holding an ordinary preview photo
# must consume the press and enter the image route without leaving a pending tap.
$photoHold = [regex]::Match($cell, '(?s)if \(YGramOption\.PREVIEW_HOLD\.enabled\(\).*?return true;').Value
foreach ($guard in @('photoImage.isInsideImage(lastTouchX, lastTouchY)', 'ChatMessageLinkPreview.webPhoto(currentMessageObject)',
        '!currentMessageObject.isSponsored()', '!currentMessageObject.hasMediaSpoilers()', '!currentMessageObject.isHiddenSensitive()',
        'instantPressed = false;', 'imagePressed = false;', 'delegate.didPressImage(this, lastTouchX, lastTouchY, false);')) {
    if (!$photoHold.Contains($guard)) { throw "Link photo hold regression in $guard" }
}
if ($photoHold.Contains('lastTouchY, true)') -or !$chat.Contains('if (fullPreview && message != null') -or
        !$chat.Contains('openPhotoViewerForMessage(cell, message)')) { throw 'Recheck URL and image routing.' }

$folders = Get-Content -Raw "$ui/Components/FilterTabsView.java"
if (!$gif.Contains('NotificationCenter.fileLoaded') -or $gif.Contains('Thread.sleep') -or
    $gif.Contains('setPositiveButton') -or !$gif.Contains('ALERT_TYPE_SPINNER') -or
    !$chat.Contains('canAddSticker(selectedObject)') -or !$cell.Contains('delegate.canOpenLooseSticker(currentMessageObject)') -or
    !$picker.Contains('TL_messages_getMyStickers') -or !$picker.Contains('Emoji.parseEmojis(value, count)') -or
    !$picker.Contains('TL_stickers_addStickerToSet') -or !$picker.Contains('if (!hasRegularPack) chooseEmoji(null)') -or
    !$picker.Contains('TL_stickers_createStickerSet') -or !$picker.Contains('fresh.id != message.getId()') -or
    !$picker.Contains('!refreshed && valid()') -or
    !$picker.Contains('UserConfig.selectedAccount == account')) {
    throw 'Check one-tap GIF conversion, tap routing and explicit owner-only sticker pack editing.'
}
if (!$saved.Contains('this::onInsetsInternal') -or !$saved.Contains('simpleActionBar.setBackButtonDrawable(null)') -or
    !$saved.Contains('FragmentFloatingButton.createDefaultLayoutParams()') -or !$saved.Contains('presentFragment(new ChatActivity(args))') -or
    !$stars.Contains('categoryMenu = createOverflow(FILTER)') -or !$stars.Contains('onShowSubMenu() { populateCategories(); }') -or $stars.Contains('choose(null)') -or
    !$folders.Contains('canvas.clipPath(tagClip)') -or !$folders.Contains('if (useFolderTags()) return;') -or
    !$export.Contains('option(list, R.string.YGramAdvanced, false') -or
    !$export.Contains('useFilters ? senders.getText()') -or !$export.Contains('useFilters ? contains.getText()')) {
    throw 'Check the embedded header, floating button, anchored category menu, folder bounds and optional filters.'
}
$photos = Get-Content -Raw "$ui/PhotoViewer.java"
$sender = Get-Content -Raw "$root/java/org/telegram/messenger/SendMessagesHelper.java"
if (!$preview.Contains('delegate.sendGifSticker(source)') -or !$keyboard.Contains('delegate.sendGifSticker(gif)') -or
    !$composer.Contains('GifSticker.start(parentFragment') -or $chat.Contains('YGRAM_GIF') -or
    $gif -match 'createStickerSet|addStickerToSet' -or $pack.Contains('YGramWAParts') -or
    !$pack.Contains('startActivityForResult') -or !$pack.Contains('open(pending.get(position))') -or
    !$photos.Contains('PhotoTimer.pick(') -or !$sender.Contains('PhotoTimer.sent(currentAccount, newMsgObj)') -or
    !$chat.Contains('lazilyAddSubItem(YGRAM_EXPORT') -or $chat.Contains('setSubItemShown(YGRAM_EXPORT') -or
    !$chat.Contains('ChatExport.allowed(ChatActivity.this)') -or !$users.Contains('toggleRemoved(position)')) {
    throw 'Check the keyboard GIF, sequential sticker transfer, timer, export and inline moderation paths.'
}
if ($saved.Contains('CategoryStrip') -or $stars.Contains('CategoryStrip') -or
    !$library.Contains('ScrollSlidingTextTabStrip') -or !$stars.Contains('args.putInt("message_id", ref.message)') -or
    !$tabs.Contains('getMessagesController().newsFeedAllowed()') -or
    !$chat.Contains('YGramOption.SAVED_SWIPE.enabled()') -or
    !$chat.Contains('message.canDeleteMessage(false, currentChat)') -or
    !$users.Contains('type == TYPE_BANNED && !isCommunity && ChatObject.canBlockUsers(currentChat)')) {
    throw 'Check native saved dialogs, categories, server News eligibility, gesture and moderation guards.'
}
if ($manifest -notmatch '(?s)<provider android:name="org\.telegram\.ui\.ygram\.wa\.XgramWaStickerProvider"[^>]+android:readPermission="com.whatsapp.sticker.READ"' -or
    $export.IndexOf('if (!filter.accepts(') -lt 0 -or
    $export.IndexOf('if (!filter.accepts(') -gt $export.IndexOf('file = attachment(')) {
    throw 'Check WhatsApp provider access and filtering before media downloads.'
}
$dialogs = Get-Content -Raw "$ui/DialogsActivity.java"
$orderSheet = Get-Content -Raw "$ui/ygram/MessageMenuOrder.java"
# A full-height sheet leaves the title under the system status bar.
if (!$orderSheet.Contains('extends UniversalFragment') -or !$orderSheet.Contains('useSimpleActionBar() { return true; }') -or
    !$orderSheet.Contains('super.createView(context)') -or $orderSheet.Contains('BottomSheet') -or
    $orderSheet.Contains('smoothScrollToPosition(') -or
    !(Get-Content -Raw "$ui/ygram/ChatOptionsSheet.java").Contains('host.presentFragment(new MessageMenuOrder())') -or
    !$chat.Contains('MessageMenuOrder.apply(options, items, icons)') -or
    !$orderSheet.Contains('listView.listenReorder(') -or !$orderSheet.Contains('listView.adapter.reorderDone()')) {
    throw 'Verify the native order page, drag handler and move controls.'
}
# Persisted option IDs may collide or change when upstream adds a message action.
$actionIds = @{}
foreach ($match in [regex]::Matches($orderSheet, 'labels\.put\((\w+),')) {
    $option = $match.Groups[1].Value
    $idMatch = [regex]::Match($chat, "\b$option\s*=\s*(\d+)\s*[,;]")
    if (!$idMatch.Success) {throw "Check the numeric message action for $option"}
    $actionId = $idMatch.Groups[1].Value
    if ($actionIds.ContainsKey($actionId)) {throw "Duplicate message action $option with ID $actionId"}
    $actionIds[$actionId] = $option
}
if (!$actionIds.Count) {throw 'Missing reorderable message actions'}
$feed = Get-Content -Raw "$ui/ygram/ActivityFeed.java"
$bot = Get-Content -Raw "$ui/ygram/BotDestinations.java"
$share = Get-Content -Raw "$ui/Components/ShareAlert.java"
if (!$saved.Contains('R.drawable.floating_pencil') -or
    $chat -notmatch '(?s)canAddSticker\(message\) && !MessageObject.isStickerHasSet\(message.getDocument\(\)\)\) \{\s+createMenu\(cell, true,' -or
    !$chat.Contains('if (showQuickForward()) return;') -or !$chat.Contains('batch.size() != canForwardMessagesCount') -or
    !$share.Contains('hideSendersNameView.setChecked(!showSendersName)') -or !$share.Contains('YGramOption.HIDE_FORWARD_NAME.enabled()')) {
    throw 'Check the loose sticker menu, Saved pencil and quick forwarding controls.'
}
if (!$dialogs.Contains('activityBell.setEnabled(visibility >= 0.95f)') -or
    !$dialogs.Contains('if (activityBell != null) checkUi_itemOptionsVisibility()') -or
    !$feed.Contains('owner != getUserConfig().getClientUserId()') -or !$feed.Contains('MessageTools.canKeep(m)') -or
    !$feed.Contains('MessageObject.getReplyToDialogId(m) == dialog') -or
    !$feed.Contains('WHERE uid=? AND mid=? AND out=1') -or $feed -match 'markDialogAsRead|sendRequest\(|getSharedPreferences\(' -or
    !$bot.Contains('if (!ready(t))') -or !$bot.Contains('TL_channelParticipantAdmin') -or
    !$bot.Contains('YGramBotConfirm') -or !$bot.Contains('TL_channels_getParticipant')) {
    throw 'Check Activity cache boundaries and the reviewed bot destination queue.'
}
$shared = Get-Content -Raw "$ui/Components/SharedMediaLayout.java"
$strip = Get-Content -Raw "$ui/Components/ScrollSlidingTextTabStrip.java"
# Source checks guard the wiring. Reproduce the transitions on hardware before release.
if (!$folders.Contains('countWidth + dp(useFolderTags() ? TAG_BADGE_GAP : -2)') -or
    !$folders.Contains('ColorUtils.calculateLuminance(badge)') -or !$folders.Contains('textCounterPaint.setColor(Color.WHITE)') -or
    !$folders.Contains('counterPaint.setColor(tagBadgeColor(tagProgress))') -or
    ([regex]::Matches($shared, 'if \(type == MEDIA_POLL\) \{\s*(?://[^\n]+\s*)?adapter = pollAdapter;')).Count -ne 2 -or
    !$shared.Contains('loadFromStart(stype)') -or !$shared.Contains('searchWas && mediaPages[a].selectedType != TAB_POLL') -or
    $feed.Contains('utyan_cache') -or $feed.Contains('asButton(MORE,') -or !$feed.Contains('expandAction = menu.addSubItem') -or
    !$tabs.Contains('SavedMessagesTab.readCachedTabs(') -or !$shared.Contains('updateTabs(!saved)') -or
    !$library.Contains('setAllowDisallowInterceptTouch(false)') -or
    !$library.Contains('ignorePreviewTouch = busy()') -or !$library.Contains('closeOpenMenuOverlay(false)') -or
    !$saved.Contains('closeOpenMenuOverlay(false)') -or !$shared.Contains('ev.getY() >= categoryContentTop()') -or
    !$strip.Contains('restoreStripBounds') -or !$feed.Contains('createOverflow(-52)') -or
    !$feed.Contains('R.drawable.msg_markunread') -or !$feed.Contains('R.drawable.msg_retry') -or
    !$feed.Contains('R.string.YGramFeedShowAll') -or !$feed.Contains('!hasSnapshot') -or
    !$feed.Contains('expandQueued = true') -or $stars.Contains('setFixedWidth(224)')) {
    throw 'Check category swipe tracking, tag reset, native overflow menus and stable Activity refresh.'
}
$strings = Get-Content -Raw "$root/res/values/strings.xml"
foreach ($match in [regex]::Matches($stars, 'formatPluralString\("([^"]+)"')) {
    $key = $match.Groups[1].Value
    if (!$strings.Contains('name="' + $key + '_other"')) {throw "Missing Starred plural $key"}
}
if ($theme.Contains('ShortcutPicker') -or $theme.Contains('TYPE_BOTTOM_BAR') -or
    !$library.Contains('extends ViewPagerFixed') -or $library.Contains('PageSwipe') -or
    !$library.Contains('!tabs.showTags() && super.onInterceptTouchEvent') -or
    !$shared.Contains('scrollSlidingTextTabStrip.showTags() && !startedTracking') -or
    !$saved.Contains('canSlideToMainTab(event, forward)') -or
    !$library.Contains('CategoryNavigation.allowParent') -or !$shared.Contains('CategoryNavigation.allowParent') -or
    !$folders.Contains('TagStyle.draw') -or !$strip.Contains('TagStyle.draw') -or !(Get-Content -Raw "$ui/Components/SharedMediaLayout.java").Contains('tabs.enableMediaTags()') -or
    !$library.Contains('tabs.selectTabWithId') -or !$library.Contains('selectedPage() == 0') -or
    !$saved.Contains('simpleActionBar.updateColors()') -or !$stars.Contains('loadingItem()') -or
    $stars.Contains('R.string.Loading') -or !$cell.Contains('starMarker = hasStar(messageObject)') -or
    !$bot.Contains('UItem.asProfileCell(c)') -or !$bot.Contains('dialogsMyChannels') -or
    !$bot.Contains('dialogsMyGroups') -or !$bot.Contains('dialogsCanAddUsers')) {
    throw 'Check shared tab styling, swipe ownership, Saved theme rebinding, star timing and native bot rows.'
}
foreach ($glyph in 'saved','star','activity') {
    $icon = "ygram_${glyph}_filled"
    $vector = [xml](Get-Content -Raw "$root/res/drawable/$icon.xml")
    if ($glyph -ne 'activity') {
        $outline = [xml](Get-Content -Raw "$root/res/drawable/ygram_${glyph}_outline.xml")
        foreach ($attribute in 'pathData','strokeWidth','strokeLineJoin','strokeLineCap') {
            if ($outline.vector.path.$attribute -ne $vector.vector.path.$attribute) {
                throw "The $glyph silhouette changes on selection ($attribute)"
            }
        }
        if ($outline.vector.path.fillColor -ne '#00000000' -or $vector.vector.path.fillColor -ne '#FFFFFFFF') {
            throw "Check $glyph outline and active fill"
        }
    }
    if ($vector.vector.viewportWidth -ne '24' -or $vector.vector.viewportHeight -ne '24' -or
        !(Get-Content -Raw "$ui/Components/glass/GlassTabView.java").Contains("R.drawable.$icon")) {throw "Check selected glyph $glyph"}
}
$labels = ([xml](Get-Content -Raw "$root/res/values/ygram.xml")).resources.string.name
if (($labels | Sort-Object -Unique).Count -ne $labels.Count) { throw 'Duplicate setting label' }
$ids = @{}
foreach ($group in 'Navigation','Appearance','Messages','Voice','Experimental') {
    if ([regex]::Matches($theme, "addYGram${group}Rows\(\);").Count -ne 2) { throw "Missing shared $group settings" }
}
if (!$theme.Contains('presentFragment(new ThemeActivity(THEME_TYPE_YGRAM))') -or
    !$theme.Contains('simpleActionBar.setTitle(context.getString(R.string.YGramSettings))')) { throw 'Missing native YGram Settings page' }
# Source wiring checks only. Light and dark rendering still require device tests.
$backdrop = Get-Content -Raw "$ui/Components/blur3/drawable/BlurredBackgroundDrawable.java"
$provider = Get-Content -Raw "$ui/Components/blur3/drawable/color/impl/BlurredBackgroundProviderImpl.java"
$cell = Get-Content -Raw "$ui/Cells/ManageChatUserCell.java"
$removed = Get-Content -Raw "$ui/ChatUsersActivity.java"
if ($backdrop.Contains('solid = Theme.getColor(Theme.key_windowBackgroundWhite)') -or
    !$provider.Contains('FLAT.enabled() ? colorTarget : 0x66000000') -or
    !$cell.Contains('optionsButton.setClickable(!selecting)') -or
    !$removed.Contains('R.string.DeselectAll') -or !$removed.Contains('menu.addItem(702, R.drawable.msg_select)')) {
    throw 'Check overlay contrast, checkbox hit testing and select-all bounds.'
}
if (!$feed.Contains('dialogs_read_inbox_max') -or !$feed.Contains('R.string.YGramReadActivity') -or
    !$feed.Contains('if (changed) listView.adapter.update(false)') -or !$feed.Contains('readKey()') -or
    !$shortcut.Contains('if (!allowed(i)) continue') -or !$tabs.Contains('ShortcutSheet.selected()')) {
    throw 'Check Activity state reconciliation and shortcut gates.'
}
if (!$settings.Contains('text.toLowerCase(java.util.Locale.ROOT).split(" ")') -or
    !$tabs.Contains('if (leftShortcut == 0) tabsView.addTabToIgnoreClick(tabs[INDEX_NEWS])') -or
    !$theme.Contains('setChecked(SharedConfig.toggleYGramOption(YGramOption.TIMED_PHOTOS))') -or
    ([regex]::Matches($theme, 'R\.string\.YGramExperimentRestartInfo')).Count -ne 2) {
    throw 'Check settings search, shortcut dragging and experiment changes.'
}
# Static lifecycle guards. Exercise the actual detach race on a phone.
$alert = Get-Content -Raw "$ui/ActionBar/AlertDialog.java"
if ($alert -notmatch 'public void onDetachedFromWindow\(\)\s*\{[^}]*cancelWindowAnimation\(\)' -or
    $alert -notmatch 'dimAnimator == animator && decor.isAttachedToWindow\(\) && decor.getParent\(\) != null') {
    throw 'A dim frame must never update a detached dialog during restart.'
}
$gifPack = Get-Content -Raw "$ui/ygram/GifPack.java"
if (!$gifPack.Contains('setCurrentAccount(account)') -or !$gifPack.Contains('getDocumentVideoThumb(gif)') -or
    !$gifPack.Contains('ImageLocation.getForDocument(thumb, gif)') -or !$gifPack.Contains('ImageLocation.getForDocument(stripped, gif)')) {
    throw 'GIF previews must use the active account and retain still-image fallbacks.'
}
$png = Get-Content -Raw "$ui/ygram/StickerPng.java"
if (!$gifPack.Contains('BatchPolicy.fits(') -or !$gifPack.Contains('BatchPolicy.canContinue(') -or
    $gifPack.Contains('onStickerSelected(') -or !$gifPack.Contains('seen.add(gif.id)') -or
    !$png.Contains('MediaColumns.IS_PENDING') -or !$png.Contains('resolver.delete(pending') -or
    !$png.Contains('removeObserver(this, NotificationCenter.fileLoadFailed)') -or
    !$bot.Contains('kick.revoke_history = false') -or !$bot.Contains('BatchPolicy.remove(') -or
    !$bot.Contains('if (!ready(t))') -or !$export.Contains('ExportProgress.copyPercent(')) {
    throw 'Check batch account, capacity, moderation and scoped file handling.'
}
$indexed = @{}
if (!$settings.Contains('R.string.YGramSettings), null, getString(R.string.Settings), R.drawable.settings_ygram, () -> f.presentFragment(new ThemeActivity(ThemeActivity.THEME_TYPE_YGRAM))')) {
    throw 'Missing direct search route to YGram Settings'
}
$indexed['YGramSettings'] = $true
foreach ($line in $settings.Split([char]10)) {
    if ($line -notmatch 'new SearchResult\((\d+), .*?R.string.(YGram\w+)\), "(\w+)", getString\(R.string.(\w+)\)') {continue}
    $id = $Matches[1]
    $label = $Matches[2]
    $row = $Matches[3]
    $destination = if ($Matches[4] -eq 'PrivacySettings') {$privacy} else {$theme}
    if ($ids.ContainsKey($id) -or $label -cnotin $labels) {throw "Bad result $id $label"}
    if ($destination -cnotmatch "\b$row\s*=.*rowCount\+\+") {throw "Missing row for $label"}
    $ids[$id] = $true
    $indexed[$label] = $true
}
$surfaces = $theme + $privacy + (Get-Content -Raw "$ui/ygram/ChatOptionsSheet.java")
foreach ($label in [regex]::Matches($surfaces, 'R\.string\.(YGram\w+)') | ForEach-Object {$_.Groups[1].Value} | Sort-Object -Unique) {
    if ($label -cnotin $labels) {throw "Missing resource $label"}
    if ($label -match 'Info$|^YGram(StarShort|SavedShort|News|Standard|Restart|Stars)$') {continue}
    if (!$indexed.ContainsKey($label)) {throw "No settings search destination for $label"}
}
if (!$indexed.Count) {throw 'Empty YGram index'}
$res = 'TMessagesProj_App/src/main/res'
$branding = [xml](Get-Content -Raw "$res/values-anydpi-v23/branding.xml")
$controller = Get-Content -Raw "$ui/LauncherIconController.java"
$variants = @(
    @{name='Default'; id=''; style='layered'},
    @{name='Vintage'; id='_6'; style='solid'},
    @{name='Aqua'; id='_4'; style='frost'},
    @{name='Premium'; id='_3'; style='layered'},
    @{name='Turbo'; id='_5'; style='layered'},
    @{name='Nox'; id='_2'; style='nox'}
)
foreach ($v in $variants) {
    $name = $v.name
    $alias = if ($name -eq 'Default') { 'ygram_icon' } else { 'ygram_icon_' + $name.ToLowerInvariant() }
    $preview = 'icon' + $v.id + '_foreground_sa'
    $binding = $branding.SelectSingleNode("//item[@type='mipmap' and @name='$preview']")
    $icon = ([xml](Get-Content -Raw "$res/drawable-v26/$alias.xml")).'adaptive-icon'
    if (!$binding -or $binding.InnerText -ne $icon.foreground.drawable -or
        !$controller.Contains("R.mipmap.$preview, R.string.AppIcon$name")) {throw "Preview mismatch for $name"}
    if ($icon.monochrome.drawable -ne '@drawable/ygram_foreground_solid') {throw "Missing solid themed Y for $name"}
    $fg = $binding.InnerText.Split('/')[1]
    $inset = ([xml](Get-Content -Raw "$res/drawable-v26/$fg.xml")).inset
    $mark = '@drawable/ygram_' + $v.style
    if ($inset.drawable -ne $mark -or $inset.inset -ne '16.666667%') {throw "Check 72 in 108 adaptive canvas for $name"}
    if ($alias -eq 'ygram_icon') {$alias = 'ygram_badge'}
    $legacy = ([xml](Get-Content -Raw "$res/drawable/$alias.xml")).'layer-list'.item
    if ($legacy[0].drawable -ne $icon.background.drawable -or $legacy[1].drawable -ne $mark) {throw "Legacy mismatch for $name"}
}
$manifest = [xml](Get-Content -Raw 'TMessagesProj_App/src/ygram/AndroidManifest.xml')
foreach ($name in 'Red','Yellow','Green','Black','Purple') {
    $alias = $manifest.manifest.application.'activity-alias' | Where-Object {$_.name -eq "org.telegram.messenger.YGram${name}Icon"}
    $asset = 'ygram_icon_' + $name.ToLowerInvariant()
    if (!$alias -or $alias.enabled -ne 'false' -or $alias.exported -ne 'true' -or
        $alias.targetActivity -ne 'org.telegram.ui.LaunchActivity' -or $alias.icon -ne "@drawable/$asset" -or
        $alias.roundIcon -ne $alias.icon -or !($alias.'intent-filter'.category.name -contains 'android.intent.category.LAUNCHER')) {
        throw "Invalid launcher accent alias for $name"
    }
    $legacy = ([xml](Get-Content -Raw "$res/drawable/$asset.xml")).'layer-list'.item
    $adaptive = ([xml](Get-Content -Raw "$res/drawable-v26/$asset.xml")).'adaptive-icon'
    $bg = 'ygram_accent_' + $name.ToLowerInvariant()
    if ($legacy[1].drawable -ne '@drawable/ygram_layered' -or $legacy[0].drawable -ne "@drawable/$bg" -or
        $adaptive.foreground.drawable -ne '@drawable/ygram_foreground' -or $adaptive.background.drawable -ne $legacy[0].drawable -or
        $adaptive.monochrome.drawable -ne '@drawable/ygram_foreground_solid' -or !$controller.Contains("R.drawable.$bg") -or
        !$controller.Contains("YGram${name}Icon")) {throw "Accent mismatch for $name"}
}
$splash = ([xml](Get-Content -Raw "$res/drawable/tg_splash_320.xml")).vector
$defaultY = ([xml](Get-Content -Raw "$res/drawable/ygram_layered.xml")).vector
if ($splash.group.path.Count -ne $defaultY.path.Count) {throw 'Splash layer count changed'}
for ($i = 0; $i -lt $defaultY.path.Count; $i++) {
    foreach ($attr in 'pathData','strokeColor','strokeWidth','strokeLineCap','strokeLineJoin') {
        if ($splash.group.path[$i].$attr -ne $defaultY.path[$i].$attr) {throw "Splash Y mismatch at layer $i ($attr)"}
    }
}
"Validated $($actionIds.Count) message actions, $($indexed.Count) search results, $($variants.Count) base launcher mappings, 5 additional accents and splash geometry."

# Alpha 3.1 consent, workload and foreground regressions.
$guard = Get-Content -Raw "$ui/ygram/BatchGuard.java"
$unban = Get-Content -Raw "$ui/ygram/UnbanSelection.java"
$viewer = Get-Content -Raw "$ui/ContentPreviewViewer.java"
$timer = Get-Content -Raw "$ui/ygram/PhotoTimer.java"
if (!$bot.Contains('admin = true, full = false') -or !$bot.Contains('confirmation.redPositive()') -or !$bot.Contains('grouped.computeIfAbsent') -or
    !$bot.Contains('guard.begin(plan.size())') -or !$unban.Contains('TL_channels_getParticipant') -or
    !$unban.Contains('p.banned_rights.view_messages') -or !$guard.Contains('batch_wait_') -or
    !$export.Contains('checkBudget(bytes)') -or !$export.Contains('guard.error(error)') -or
    !$stars.Contains('queued.removeFirst()') -or !$timer.Contains('requestTimedPhotoDeletion')) {
    throw 'Check moderation consent, account waits, fetch limits and timer acknowledgement.'
}
if (!$viewer.Contains('parentActivity.getString(org.telegram.ui.ygram.StickerPng.label') -or
    !$png.Contains('MediaStore.Downloads') -or !$png.Contains('YGramSaveWebm') -or !$png.Contains('YGramSaveTgs') -or
    !$pack.Contains('StickerPng.eligible') -or !$gifPack.Contains('TL_photoStrippedSize') -or
    !$gifPack.Contains('GridView grid') -or !$theme.Contains('LauncherIconController.currentAccent() != null') -or
    !$controller.Contains('applyPending()') -or $manifest.manifest.application.allowBackup -ne 'false') {
    throw 'Check alternate sticker formats, GIF thumbnails, icon visibility and backup policy.'
}
foreach ($path in $defaultY.path) {
    $rgb = $path.strokeColor.Substring($path.strokeColor.Length - 6)
    if ($rgb.Substring(0,2) -ne $rgb.Substring(2,2) -or $rgb.Substring(2,2) -ne $rgb.Substring(4,2)) {
        throw 'Default Y contains a fixed color cast'
    }
}
'Validated security and UI source guards.'

foreach ($label in @('YGramChanges', 'YGramDisclosure', 'YGramReport', 'YGramDiagnostics')) {
    if (!$indexed.ContainsKey($label)) {throw "Missing public release help row $label"}
}
$helpSource = Get-Content -Raw "$ui/ygram/ReleaseHelp.java"
if ($helpSource -match 'UserConfig|MessagesController|SharedPreferences|ANDROID_ID|Build.SERIAL|getDeviceId|Build.FINGERPRINT' -or
    !$helpSource.Contains('https://github.com/abhatia1435/YGram/issues/new?template=bug_report.md')) {
    throw 'Review diagnostic privacy and the issue destination.'
}

# English intro at 408 dpi on the Pixel. Confirm actual line breaks on the signed build too.
$intro = ([xml](Get-Content 'TMessagesProj_App/src/main/res/values/strings.xml' -Raw -Encoding UTF8)).resources.string |
    Where-Object { $_.name -eq 'Page1Message' }
$lines = @($intro.InnerText.Replace('**', '') -split '\\n')
if ($lines.Count -ne 2 -or $lines[0] -notmatch 'independent.*Telegram API' -or
    ($lines | Where-Object { $_.Length -gt 36 -or !$_.Trim() })) {
    throw 'Keep the independent client disclosure and sign-in prompt on two short lines.'
}

# UI-ARCHIVE-01: the visible archive foreground must cover a shaped avatar base.
$avatar = Get-Content -Raw "$ui/Components/AvatarDrawable.java"
$archiveForeground = [regex]::Match($avatar, '(?s)if \(archivedAvatarProgress != 0\) \{(.+?)if \(Theme\.dialogs_archiveAvatarDrawableRecolored\)').Groups[1].Value
if ($archiveForeground -notmatch 'if \(roundRadius > 0\)' -or
    $archiveForeground -notmatch 'drawRoundRect\(' -or
    $archiveForeground -notmatch 'roundRadius \* archivedAvatarProgress' -or
    $archiveForeground -notmatch 'size / 2\.0f \* archivedAvatarProgress') {
    throw 'UI-ARCHIVE-01: archive foreground must match the avatar outline and preserve circular reveal.'
}
"Validated UI-ARCHIVE-01 archive outline guard. Device checks are separate."
