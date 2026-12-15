package functionhook.oldwu.client.screen;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import functionhook.oldwu.client.PhoneClientNetworking;
import functionhook.oldwu.network.PhoneNetworking;

/**
 * “老吴牌手机”界面。
 *
 * <p>打开后先进入手机桌面，桌面上有两个 App：
 * <ul>
 *   <li>老吴音频：选择 19 段老吴音频之一并播放（播放即拱火）；</li>
 *   <li>自定义猫：查看和编辑附近的猫（名字、等级、好猫值、驯服状态、所属玩家）。</li>
 * </ul>
 * 界面只展示服务端发来的快照；所有实际修改都由服务端校验后执行并回发新快照。
 */
public class LaowuPhoneScreen extends Screen {
	/** 竖屏手机最大高度；宽度由 20:9 的纵横比实时计算。 */
	private static final int PHONE_MAX_H = 266;

	private static final int COLOR_BEZEL = 0xFF05070A;
	private static final int COLOR_BODY = 0xFF2A2F38;
	private static final int COLOR_BODY_EDGE = 0xFF4A5260;
	private static final int COLOR_WALLPAPER = 0xFF0E2233;
	private static final int COLOR_CARD = 0xFF16374D;
	private static final int COLOR_CARD_EDGE = 0xFF2A5573;
	private static final int COLOR_TITLE = 0xFFD7F58C;
	private static final int COLOR_TEXT = 0xFFE6EAD9;
	private static final int COLOR_MUTED = 0xFF93A7A0;
	private static final int COLOR_ACCENT = 0xFFFFD166;
	private static final int COLOR_GOOD = 0xFF9BD770;
	private static final int COLOR_BAD = 0xFFFF8E7A;
	private static final int COLOR_STATUS_BAR = 0xFFEAF2F5;

	private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

	/** 界面关闭再打开时记住上次选中的音频。 */
	private static int rememberedSongIndex = 0;

	private enum AppPage {
		HOME,
		MUSIC,
		CAT
	}

	private static final String[] SONG_IDS = {
		"laowu_1_1", "laowu_1_2", "laowu_1_3", "laowu_1_4", "laowu_1_5",
		"laowu_2_1", "laowu_2_2", "laowu_2_3", "laowu_2_4", "laowu_2_5",
		"laowu_2_6", "laowu_2_7", "laowu_2_8", "laowu_2_9",
		"laowu_3_1", "laowu_3_2", "laowu_3_3", "laowu_3_4", "laowu_3_5"
	};

	private AppPage page = AppPage.HOME;
	private int songIndex = rememberedSongIndex;
	private List<PhoneNetworking.CatEntry> cats = List.of();
	private List<PhoneNetworking.PlayerEntry> players = List.of();
	private int selectedCatIndex = 0;
	private boolean requestedSnapshot = false;

	private String editingName = "";
	private String editingLevel = "1";
	private String editingGood = "0";
	private boolean editingTamed = false;
	private String editingOwnerId = "";
	private String editingOwnerName = "";

	private String status = "正在读取附近的猫……";
	private int statusColor = COLOR_MUTED;

	private EditBox nameBox;
	private EditBox levelBox;
	private EditBox goodBox;
	private Button tameButton;
	private Button ownerButton;
	private Button saveButton;
	private Button prevCatButton;
	private Button nextCatButton;
	private Button prevSongButton;
	private Button playButton;
	private Button nextSongButton;

	public LaowuPhoneScreen() {
		super(Component.literal("老吴牌手机"));
	}

	/**
	 * 手机界面要和服务器实时收发快照/修改请求；单人游戏里若默认暂停集成服务端，
	 * 数据包不会被及时处理，所以这里和容器界面一样不暂停游戏。
	 */
	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		super.init();
		if (!requestedSnapshot) {
			requestedSnapshot = true;
			PhoneClientNetworking.requestSnapshot();
		}

		switch (this.page) {
			case HOME -> buildHome();
			case MUSIC -> buildMusicApp();
			case CAT -> buildCatApp();
		}
		syncWidgetStates();
	}

	private void openPage(AppPage newPage) {
		this.page = newPage;
		if (newPage == AppPage.CAT) {
			this.status = "正在读取附近的猫……";
			this.statusColor = COLOR_MUTED;
			PhoneClientNetworking.requestSnapshot();
		}
		resetAppWidgetReferences();
		this.clearWidgets();
		this.init();
	}

	private void resetAppWidgetReferences() {
		this.nameBox = null;
		this.levelBox = null;
		this.goodBox = null;
		this.tameButton = null;
		this.ownerButton = null;
		this.saveButton = null;
		this.prevCatButton = null;
		this.nextCatButton = null;
		this.prevSongButton = null;
		this.playButton = null;
		this.nextSongButton = null;
	}

	// ------------------------------------------------------------------
	// 桌面
	// ------------------------------------------------------------------

	private void buildHome() {
		int iconSize = homeIconSize();
		int iconY = homeIconY();
		// 按钮只作为点击热区；外观由 extractRenderState 自己绘制成 App 图标。
		this.addRenderableWidget(Button.builder(Component.empty(), button -> openPage(AppPage.MUSIC))
			.bounds(homeIconX(0), iconY, iconSize, iconSize).build());
		this.addRenderableWidget(Button.builder(Component.empty(), button -> openPage(AppPage.CAT))
			.bounds(homeIconX(1), iconY, iconSize, iconSize).build());
	}

	// ------------------------------------------------------------------
	// 老吴音频 App
	// ------------------------------------------------------------------

	private void buildMusicApp() {
		int x0 = contentX();
		int w = contentW();
		int buttonsY = musicButtonsY();
		int buttonHeight = 18;
		int sideWidth = 16;
		int gap = 1;
		int playWidth = w - 2 * sideWidth - 2 * gap;
		int headerY = appHeaderY();
		int headerH = appHeaderHeight();

		this.addRenderableWidget(Button.builder(Component.literal("<"), button -> openPage(AppPage.HOME))
			.bounds(backButtonX(), headerY, 18, headerH).build());
		this.prevSongButton = this.addRenderableWidget(Button.builder(Component.literal("<"), button -> changeSong(-1))
			.bounds(x0, buttonsY, sideWidth, buttonHeight).build());
		this.playButton = this.addRenderableWidget(Button.builder(Component.literal("播放并拱火"), button -> playSong())
			.bounds(x0 + sideWidth + gap, buttonsY, playWidth, buttonHeight).build());
		this.nextSongButton = this.addRenderableWidget(Button.builder(Component.literal(">"), button -> changeSong(1))
			.bounds(x0 + w - sideWidth, buttonsY, sideWidth, buttonHeight).build());
	}

	private void changeSong(int delta) {
		this.songIndex = Math.floorMod(this.songIndex + delta, SONG_IDS.length);
		rememberedSongIndex = this.songIndex;
	}

	private void playSong() {
		if (PhoneClientNetworking.isPhoneAudioPlaying()) {
			return;
		}
		PhoneClientNetworking.playSong(this.songIndex);
	}

	// ------------------------------------------------------------------
	// 自定义猫 App
	// ------------------------------------------------------------------

	private void buildCatApp() {
		int px = panelX();
		int x0 = contentX();
		int w = contentW();
		int headerY = appHeaderY();
		int headerH = appHeaderHeight();
		int selectorY = catSelectorY();
		int selectorH = 16;
		int selectorButtonW = 18;
		int nameBoxY = catNameBoxY();
		int statsBoxY = catStatsBoxY();
		int fieldHeight = 16;
		int levelWidth = catLevelWidth();
		int goodX = catGoodX();
		int buttonH = 17;

		this.addRenderableWidget(Button.builder(Component.literal("<"), button -> openPage(AppPage.HOME))
			.bounds(backButtonX(), headerY, 18, headerH).build());
		this.addRenderableWidget(Button.builder(Component.literal("刷新"), button -> refreshCats())
			.bounds(px + phoneW() - 10 - 26, headerY, 26, headerH).build());

		this.prevCatButton = this.addRenderableWidget(Button.builder(Component.literal("<"), button -> changeCat(-1))
			.bounds(x0, selectorY, selectorButtonW, selectorH).build());
		this.nextCatButton = this.addRenderableWidget(Button.builder(Component.literal(">"), button -> changeCat(1))
			.bounds(x0 + w - selectorButtonW, selectorY, selectorButtonW, selectorH).build());

		this.nameBox = new EditBox(this.font, x0, nameBoxY, w, fieldHeight, Component.literal("名字"));
		this.nameBox.setMaxLength(PhoneNetworking.MAX_NAME_LENGTH);
		this.nameBox.setValue(this.editingName);
		this.nameBox.setResponder(value -> this.editingName = value);
		this.addRenderableWidget(this.nameBox);

		this.levelBox = new EditBox(this.font, x0, statsBoxY, levelWidth, fieldHeight, Component.literal("等级"));
		this.levelBox.setMaxLength(3);
		this.levelBox.setValue(this.editingLevel);
		this.levelBox.setResponder(value -> this.editingLevel = value);
		this.addRenderableWidget(this.levelBox);

		this.goodBox = new EditBox(this.font, goodX, statsBoxY, x0 + w - goodX, fieldHeight, Component.literal("好猫值"));
		this.goodBox.setMaxLength(3);
		this.goodBox.setValue(this.editingGood);
		this.goodBox.setResponder(value -> this.editingGood = value);
		this.addRenderableWidget(this.goodBox);

		this.tameButton = this.addRenderableWidget(Button.builder(tameLabel(), button -> toggleTamed())
			.bounds(x0, catTameY(), w, buttonH).build());
		this.ownerButton = this.addRenderableWidget(Button.builder(ownerLabel(), button -> cycleOwner())
			.bounds(x0, catOwnerY(), w, buttonH).build());
		this.saveButton = this.addRenderableWidget(Button.builder(Component.literal("保存修改"), button -> saveCat())
			.bounds(x0, catSaveY(), w, buttonH).build());
	}

	public void onSnapshot(PhoneNetworking.SnapshotPayload payload) {
		UUID previous = selectedCatUuid();
		this.cats = List.copyOf(payload.cats());
		this.players = List.copyOf(payload.players());

		int newIndex = 0;
		if (previous != null) {
			for (int i = 0; i < this.cats.size(); i++) {
				if (this.cats.get(i).id().equals(previous)) {
					newIndex = i;
					break;
				}
			}
		}
		this.selectedCatIndex = this.cats.isEmpty() ? 0 : Math.min(newIndex, this.cats.size() - 1);
		loadFieldsFromSelectedCat();
		this.status = this.cats.isEmpty()
			? "附近 " + (int) PhoneNetworking.MAX_CAT_RANGE + " 格内没有猫。"
			: "已读取 " + this.cats.size() + " 只猫。";
		this.statusColor = COLOR_MUTED;
		syncWidgetStates();
	}

	private UUID selectedCatUuid() {
		if (this.cats.isEmpty()) {
			return null;
		}
		return this.cats.get(this.selectedCatIndex).id();
	}

	private void loadFieldsFromSelectedCat() {
		if (this.cats.isEmpty()) {
			this.editingName = "";
			this.editingLevel = "1";
			this.editingGood = "0";
			this.editingTamed = false;
			this.editingOwnerId = "";
			this.editingOwnerName = "";
			return;
		}
		PhoneNetworking.CatEntry cat = this.cats.get(this.selectedCatIndex);
		this.editingName = cat.customName();
		this.editingLevel = Integer.toString(cat.level());
		this.editingGood = Integer.toString(cat.goodValue());
		this.editingTamed = cat.tamed();
		this.editingOwnerId = cat.ownerId();
		this.editingOwnerName = cat.ownerName();
	}

	private void syncWidgetStates() {
		if (this.nameBox != null) {
			this.nameBox.setValue(this.editingName);
		}
		if (this.levelBox != null) {
			this.levelBox.setValue(this.editingLevel);
		}
		if (this.goodBox != null) {
			this.goodBox.setValue(this.editingGood);
		}
		if (this.tameButton != null) {
			this.tameButton.setMessage(tameLabel());
		}
		if (this.ownerButton != null) {
			this.ownerButton.setMessage(ownerLabel());
		}
		boolean hasCat = !this.cats.isEmpty();
		boolean hasMultiple = this.cats.size() > 1;
		if (this.prevCatButton != null) {
			this.prevCatButton.active = hasMultiple;
			this.nextCatButton.active = hasMultiple;
		}
		if (this.saveButton != null) {
			this.saveButton.active = hasCat;
			this.tameButton.active = hasCat;
			this.ownerButton.active = hasCat;
		}
		syncMusicWidgets();
	}

	private void syncMusicWidgets() {
		boolean playing = PhoneClientNetworking.isPhoneAudioPlaying();
		if (this.playButton != null) {
			this.playButton.active = !playing;
			String label = playing ? "播放中…" : (contentW() >= 88 ? "播放并拱火" : "播放");
			this.playButton.setMessage(Component.literal(label));
		}
		if (this.prevSongButton != null) {
			this.prevSongButton.active = !playing;
		}
		if (this.nextSongButton != null) {
			this.nextSongButton.active = !playing;
		}
	}

	/** 服务端广播播放状态后刷新音乐 App 的按钮。 */
	public void onPlaybackState(PhoneNetworking.PlaybackPayload payload) {
		syncMusicWidgets();
	}

	private Component tameLabel() {
		return Component.literal("驯服：" + (this.editingTamed ? "是" : "否"));
	}

	private Component ownerLabel() {
		String display = this.editingOwnerId.isEmpty()
			? "无"
			: (this.editingOwnerName.isEmpty() ? this.editingOwnerId : this.editingOwnerName);
		return Component.literal(fit("所属玩家：" + display, contentW() - 8));
	}

	private void refreshCats() {
		PhoneClientNetworking.requestSnapshot();
		this.status = "正在刷新猫列表……";
		this.statusColor = COLOR_MUTED;
	}

	private void changeCat(int delta) {
		if (this.cats.isEmpty()) {
			return;
		}
		this.selectedCatIndex = Math.floorMod(this.selectedCatIndex + delta, this.cats.size());
		loadFieldsFromSelectedCat();
		this.status = "已选择第 " + (this.selectedCatIndex + 1) + " 只猫。";
		this.statusColor = COLOR_MUTED;
		syncWidgetStates();
	}

	private void toggleTamed() {
		if (this.cats.isEmpty()) {
			return;
		}
		this.editingTamed = !this.editingTamed;
		if (this.editingTamed && this.editingOwnerId.isEmpty() && this.minecraft != null && this.minecraft.player != null) {
			this.editingOwnerId = this.minecraft.player.getUUID().toString();
			this.editingOwnerName = this.minecraft.player.getName().getString();
		}
		syncWidgetStates();
	}

	private void cycleOwner() {
		if (this.cats.isEmpty()) {
			return;
		}
		List<OwnerOption> options = new ArrayList<>();
		options.add(new OwnerOption("", "无"));
		for (PhoneNetworking.PlayerEntry player : this.players) {
			options.add(new OwnerOption(player.id().toString(), player.name()));
		}
		if (!this.editingOwnerId.isEmpty()) {
			boolean present = options.stream().anyMatch(option -> option.id().equals(this.editingOwnerId));
			if (!present) {
				options.add(new OwnerOption(this.editingOwnerId,
					this.editingOwnerName.isEmpty() ? this.editingOwnerId : this.editingOwnerName));
			}
		}
		int current = 0;
		for (int i = 0; i < options.size(); i++) {
			if (options.get(i).id().equals(this.editingOwnerId)) {
				current = i;
				break;
			}
		}
		OwnerOption next = options.get((current + 1) % options.size());
		this.editingOwnerId = next.id();
		this.editingOwnerName = next.name();
		syncWidgetStates();
	}

	private void saveCat() {
		if (this.cats.isEmpty()) {
			this.status = "没有选中的猫。";
			this.statusColor = COLOR_BAD;
			return;
		}
		PhoneNetworking.CatEntry cat = this.cats.get(this.selectedCatIndex);
		int level = parseIntOrDefault(this.editingLevel, cat.level());
		int goodValue = parseIntOrDefault(this.editingGood, cat.goodValue());
		PhoneClientNetworking.saveCat(cat.id(), this.editingName.strip(), level, goodValue,
			this.editingTamed, this.editingOwnerId);
		this.status = "已发送保存请求……";
		this.statusColor = COLOR_GOOD;
	}

	private static int parseIntOrDefault(String text, int fallback) {
		try {
			return Integer.parseInt(text.strip());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	// ------------------------------------------------------------------
	// 渲染
	// ------------------------------------------------------------------

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		drawPhoneShell(graphics);

		if (this.page == AppPage.HOME) {
			super.extractRenderState(graphics, mouseX, mouseY, partialTick);
			drawHomeScreen(graphics);
		} else {
			if (this.page == AppPage.MUSIC) {
				drawMusicApp(graphics);
			} else {
				drawCatApp(graphics);
			}
			super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		}

		drawHomeIndicator(graphics);
	}

	private int phoneW() {
		return (int) Math.round(phoneH() * 9.0 / 20.0);
	}

	private int phoneH() {
		return Math.min(PHONE_MAX_H, this.height - 8);
	}

	private int panelX() {
		return (this.width - phoneW()) / 2;
	}

	private int panelY() {
		return (this.height - phoneH()) / 2;
	}

	private int contentX() {
		return panelX() + 12;
	}

	private int contentW() {
		return phoneW() - 24;
	}

	private int appHeaderY() {
		return panelY() + 30;
	}

	private int appHeaderHeight() {
		return 16;
	}

	private int backButtonX() {
		return panelX() + 10;
	}

	private int appTitleX() {
		return panelX() + 30;
	}

	private int appTitleY() {
		return panelY() + 34;
	}

	private int homeIconY() {
		return panelY() + 56;
	}

	private int homeIconGap() {
		return 8;
	}

	private int homeIconSize() {
		return Math.max(24, (contentW() - homeIconGap()) / 2);
	}

	private int homeIconX(int index) {
		int iconSize = homeIconSize();
		int total = iconSize * 2 + homeIconGap();
		return panelX() + (phoneW() - total) / 2 + index * (iconSize + homeIconGap());
	}

	private int musicButtonsY() {
		return panelY() + 158;
	}

	private int catSelectorY() {
		return panelY() + 50;
	}

	private int catInfoY() {
		return catSelectorY() + 19;
	}

	private int catNameLabelY() {
		return catSelectorY() + 33;
	}

	private int catNameBoxY() {
		return catSelectorY() + 42;
	}

	private int catStatsLabelY() {
		return catSelectorY() + 62;
	}

	private int catStatsBoxY() {
		return catSelectorY() + 71;
	}

	private int catTameY() {
		return catSelectorY() + 91;
	}

	private int catOwnerY() {
		return catSelectorY() + 111;
	}

	private int catSaveY() {
		return catSelectorY() + 131;
	}

	private int catStatusY() {
		return catSelectorY() + 152;
	}

	private int catLevelWidth() {
		return (contentW() - 4) / 2;
	}

	private int catGoodX() {
		return contentX() + catLevelWidth() + 4;
	}

	private void drawPhoneShell(GuiGraphicsExtractor graphics) {
		int px = panelX();
		int py = panelY();
		int width = phoneW();
		int height = phoneH();
		int sx = px + 8;
		int sy = py + 8;
		int sw = width - 16;
		int sh = height - 16;
		int radius = Math.min(22, Math.max(12, width / 6));

		// 外壳：深色描边 + 金属中框 + 圆角屏幕
		fillRounded(graphics, px - 4, py - 4, width + 8, height + 8, radius + 2, COLOR_BEZEL);
		fillRounded(graphics, px, py, width, height, radius, COLOR_BODY);
		fillRounded(graphics, px + 2, py + 2, width - 4, height - 4, Math.max(1, radius - 1), COLOR_BODY_EDGE);
		fillRounded(graphics, sx, sy, sw, sh, Math.max(8, radius - 4), COLOR_WALLPAPER);

		// 状态栏：左侧系统时间，中间灵动岛，右侧信号与电量
		graphics.text(this.font, LocalTime.now().format(CLOCK_FORMAT), sx + 12, sy + 9, COLOR_STATUS_BAR);
		int batteryX = sx + sw - 24;
		int barX = batteryX - 15;
		int barBottom = sy + 17;
		for (int i = 0; i < 4; i++) {
			int barHeight = 3 + i * 2;
			graphics.fill(barX + i * 3, barBottom - barHeight, barX + i * 3 + 2, barBottom, COLOR_STATUS_BAR);
		}
		int batteryY = sy + 9;
		fillRounded(graphics, batteryX, batteryY, 17, 9, 2, COLOR_STATUS_BAR);
		fillRounded(graphics, batteryX + 2, batteryY + 2, 13, 5, 1, COLOR_WALLPAPER);
		fillRounded(graphics, batteryX + 4, batteryY + 4, 10, 2, 1, COLOR_GOOD);
		graphics.fill(batteryX + 18, batteryY + 3, batteryX + 20, batteryY + 6, COLOR_STATUS_BAR);
		if (width >= 118) {
			fillRounded(graphics, this.width / 2 - 6, sy + 5, 12, 7, 3, COLOR_BEZEL);
		}
	}

	private void drawHomeScreen(GuiGraphicsExtractor graphics) {
		int py = panelY();
		int iconSize = homeIconSize();
		int iconY = homeIconY();
		int musicX = homeIconX(0);
		int catX = homeIconX(1);
		float scale = iconSize / 58.0F;

		// 盖住 Button 的默认背景，重画成手机 App 图标
		graphics.fill(musicX, iconY, musicX + iconSize, iconY + iconSize, COLOR_WALLPAPER);
		graphics.fill(catX, iconY, catX + iconSize, iconY + iconSize, COLOR_WALLPAPER);

		int corner = Math.max(7, Math.round(14 * scale));
		int inset = Math.max(1, Math.round(3 * scale));
		int shineHeight = Math.max(4, Math.round(12 * scale));
		fillRounded(graphics, musicX, iconY, iconSize, iconSize, corner, 0xFFE39B3A);
		fillRounded(graphics, musicX + inset, iconY + inset, iconSize - inset * 2, shineHeight,
			Math.max(2, shineHeight / 2), 0x33FFFFFF);

		// 音乐 App 图标：白色双音符
		int white = 0xFFFFFFFF;
		graphics.fill(musicX + Math.round(16 * scale), iconY + Math.round(38 * scale),
			musicX + Math.round(24 * scale), iconY + Math.round(46 * scale), white);
		graphics.fill(musicX + Math.round(34 * scale), iconY + Math.round(34 * scale),
			musicX + Math.round(42 * scale), iconY + Math.round(42 * scale), white);
		graphics.fill(musicX + Math.round(21 * scale), iconY + Math.round(17 * scale),
			musicX + Math.round(24 * scale), iconY + Math.round(41 * scale), white);
		graphics.fill(musicX + Math.round(39 * scale), iconY + Math.round(13 * scale),
			musicX + Math.round(42 * scale), iconY + Math.round(37 * scale), white);
		graphics.fill(musicX + Math.round(21 * scale), iconY + Math.round(17 * scale),
			musicX + Math.round(42 * scale), iconY + Math.round(22 * scale), white);
		graphics.fill(musicX + Math.round(21 * scale), iconY + Math.round(28 * scale),
			musicX + Math.round(42 * scale), iconY + Math.round(32 * scale), white);

		fillRounded(graphics, catX, iconY, iconSize, iconSize, corner, 0xFF4D8DF7);
		fillRounded(graphics, catX + inset, iconY + inset, iconSize - inset * 2, shineHeight,
			Math.max(2, shineHeight / 2), 0x33FFFFFF);

		// 自定义猫 App 图标：白色猫爪印
		int cx = catX + iconSize / 2;
		int toeRx = Math.max(1, Math.round(5 * scale));
		int toeRy = Math.max(1, Math.round(6 * scale));
		fillOval(graphics, cx, iconY + Math.round(38 * scale),
			Math.max(1, Math.round(12 * scale)), Math.max(1, Math.round(9 * scale)), white);
		fillOval(graphics, cx - Math.round(15 * scale), iconY + Math.round(25 * scale), toeRx, toeRy, white);
		fillOval(graphics, cx - Math.round(5 * scale), iconY + Math.round(19 * scale), toeRx, toeRy, white);
		fillOval(graphics, cx + Math.round(5 * scale), iconY + Math.round(19 * scale), toeRx, toeRy, white);
		fillOval(graphics, cx + Math.round(15 * scale), iconY + Math.round(25 * scale), toeRx, toeRy, white);

		graphics.centeredText(this.font, "老吴牌手机", this.width / 2, py + 29, COLOR_TITLE);
		graphics.centeredText(this.font, "LaoWu OS", this.width / 2, py + 41, COLOR_MUTED);
		graphics.centeredText(this.font, "老吴音频", musicX + iconSize / 2, iconY + iconSize + 6, COLOR_TEXT);
		graphics.centeredText(this.font, "自定义猫", catX + iconSize / 2, iconY + iconSize + 6, COLOR_TEXT);

		// 桌面分页圆点
		int dotsY = py + phoneH() - 72;
		for (int i = 0; i < 3; i++) {
			fillOval(graphics, this.width / 2 - 12 + i * 12, dotsY, i == 0 ? 3 : 2, i == 0 ? 3 : 2,
				i == 0 ? COLOR_TEXT : 0x66FFFFFF);
		}
		graphics.centeredText(this.font, "点击图标打开应用", this.width / 2, py + phoneH() - 56, COLOR_MUTED);
	}

	private void drawMusicApp(GuiGraphicsExtractor graphics) {
		int py = panelY();
		int x0 = contentX();
		int w = contentW();
		boolean playing = PhoneClientNetworking.isPhoneAudioPlaying();
		int playingIndex = PhoneClientNetworking.getPlayingSongIndex();
		int displayIndex = playing && playingIndex >= 0 && playingIndex < SONG_IDS.length
			? playingIndex
			: this.songIndex;

		graphics.text(this.font, "老吴音频", appTitleX(), appTitleY(), COLOR_TITLE);

		// 正在播放卡片：只有真正播放时才跳动并高亮。
		int cardY = py + 50;
		int cardH = 64;
		int cardRadius = 12;
		fillRounded(graphics, x0, cardY, w, cardH, cardRadius, COLOR_CARD);
		fillRounded(graphics, x0 + 2, cardY + 2, w - 4, cardH - 4, Math.max(1, cardRadius - 2), COLOR_CARD);
		graphics.text(this.font, playing ? "正在播放音频" : "NOW PLAYING", x0 + 10, cardY + 5,
			playing ? COLOR_ACCENT : COLOR_MUTED);

		int[] fullHeights = {14, 26, 40, 22, 34, 48, 24, 38, 16};
		boolean roomy = w >= 90;
		int barWidth = roomy ? 6 : 4;
		int gap = roomy ? 4 : 3;
		int total = fullHeights.length * barWidth + (fullHeights.length - 1) * gap;
		int startX = this.width / 2 - total / 2;
		int bottom = cardY + cardH - 8;
		int pulse = playing ? (int) ((System.currentTimeMillis() / 130L) % 3) : 0;
		for (int i = 0; i < fullHeights.length; i++) {
			int height = Math.max(8, fullHeights[i] * 55 / 100);
			if (playing) {
				height += ((i + pulse) % 3) * 2;
			}
			int barY = bottom - height;
			int color = playing ? (i % 2 == 0 ? COLOR_GOOD : COLOR_ACCENT) : COLOR_CARD_EDGE;
			fillRounded(graphics, startX + i * (barWidth + gap), barY, barWidth, height, 3, color);
		}

		graphics.centeredText(this.font, "老吴音频 " + (displayIndex + 1) + " / " + SONG_IDS.length,
			this.width / 2, py + 118, COLOR_TEXT);
		graphics.centeredText(this.font, SONG_IDS[displayIndex], this.width / 2, py + 131, COLOR_ACCENT);
		String message = playing ? "正在播放音频" : "点击播放即拱火";
		graphics.centeredText(this.font, fit(message, w - 4), this.width / 2, py + 146,
			playing ? COLOR_GOOD : COLOR_MUTED);

		int hintY = Math.max(py + 183, py + phoneH() - 70);
		graphics.text(this.font, fit("播放即拱火", w), x0, hintY, COLOR_MUTED);
		graphics.text(this.font, fit("16格内空闲猫", w), x0, hintY + 10, COLOR_TEXT);
		graphics.text(this.font, fit("≥2只最近两只对峙", w), x0, hintY + 20, COLOR_TEXT);
		if (w >= 88) {
			graphics.text(this.font, fit("单只须驯服/绝世好猫", w), x0, hintY + 30, COLOR_TEXT);
		}
	}

	private void drawCatApp(GuiGraphicsExtractor graphics) {
		int py = panelY();
		int x0 = contentX();
		int w = contentW();

		graphics.text(this.font, "自定义猫", appTitleX(), appTitleY(), COLOR_TITLE);

		boolean hasCat = !this.cats.isEmpty();
		graphics.centeredText(this.font, hasCat ? (this.selectedCatIndex + 1) + " / " + this.cats.size() : "- / -",
			this.width / 2, catSelectorY() + 4, hasCat ? COLOR_TEXT : COLOR_MUTED);

		String text;
		if (hasCat) {
			PhoneNetworking.CatEntry cat = this.cats.get(this.selectedCatIndex);
			text = cat.displayName() + " · " + cat.distance() + "格";
		} else {
			text = "附近没有可管理的猫";
		}
		graphics.centeredText(this.font, fit(text, w), this.width / 2, catInfoY(),
			hasCat ? COLOR_TITLE : COLOR_MUTED);

		graphics.text(this.font, fit("名字(空=默认名)", w), x0, catNameLabelY(), COLOR_MUTED);
		graphics.text(this.font, "等级", x0, catStatsLabelY(), COLOR_MUTED);
		graphics.text(this.font, "好猫值", catGoodX(), catStatsLabelY(), COLOR_MUTED);

		graphics.centeredText(this.font, fit(this.status, w), this.width / 2, catStatusY(), this.statusColor);
		if (phoneH() >= 250) {
			graphics.centeredText(this.font, fit("名字留空=恢复默认名", w), this.width / 2,
				py + phoneH() - 52, COLOR_MUTED);
		}
	}

	private void drawHomeIndicator(GuiGraphicsExtractor graphics) {
		int py = panelY();
		fillRounded(graphics, this.width / 2 - 44, py + phoneH() - 12, 88, 3, 2, 0xAAFFFFFF);
	}

	private String fit(String text, int maxWidth) {
		if (this.font.width(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "…";
		int end = text.length();
		while (end > 0 && this.font.width(text.substring(0, end) + ellipsis) > maxWidth) {
			end--;
		}
		return text.substring(0, end) + ellipsis;
	}

	private static void fillRounded(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, int color) {
		int r = Math.min(radius, Math.min(w, h) / 2);
		for (int i = 0; i < r; i++) {
			int inset = r - i;
			graphics.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
			graphics.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
		}
		graphics.fill(x, y + r, x + w, y + h - r, color);
	}

	private static void fillOval(GuiGraphicsExtractor graphics, int cx, int cy, int rx, int ry, int color) {
		for (int dy = -ry; dy <= ry; dy++) {
			double t = 1.0 - (double) (dy * dy) / (double) (ry * ry);
			int half = (int) Math.round(rx * Math.sqrt(Math.max(0.0, t)));
			graphics.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
		}
	}

	private record OwnerOption(String id, String name) {
	}
}
