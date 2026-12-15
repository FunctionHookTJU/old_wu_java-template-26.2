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
	private static final int PHONE_W = 292;
	private static final int PHONE_H = 452;
	private static final int CONTENT_X_OFFSET = 22;
	private static final int CONTENT_W = 248;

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
	private String musicStatus = "选择曲目后点击播放";

	private EditBox nameBox;
	private EditBox levelBox;
	private EditBox goodBox;
	private Button tameButton;
	private Button ownerButton;
	private Button saveButton;
	private Button prevCatButton;
	private Button nextCatButton;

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
		} else if (newPage == AppPage.MUSIC) {
			this.musicStatus = "选择曲目后点击播放";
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
	}

	// ------------------------------------------------------------------
	// 桌面
	// ------------------------------------------------------------------

	private void buildHome() {
		int px = panelX();
		int py = panelY();
		int iconSize = 58;
		int iconY = py + 104;
		// 按钮只作为点击热区；外观由 extractRenderState 自己绘制成 App 图标。
		this.addRenderableWidget(Button.builder(Component.empty(), button -> openPage(AppPage.MUSIC))
			.bounds(px + 70, iconY, iconSize, iconSize).build());
		this.addRenderableWidget(Button.builder(Component.empty(), button -> openPage(AppPage.CAT))
			.bounds(px + 166, iconY, iconSize, iconSize).build());
	}

	// ------------------------------------------------------------------
	// 老吴音频 App
	// ------------------------------------------------------------------

	private void buildMusicApp() {
		int px = panelX();
		int py = panelY();
		int x0 = px + CONTENT_X_OFFSET;

		this.addRenderableWidget(Button.builder(Component.literal("<"), button -> openPage(AppPage.HOME))
			.bounds(px + 18, py + 32, 24, 18).build());
		this.addRenderableWidget(Button.builder(Component.literal("<"), button -> changeSong(-1))
			.bounds(x0, py + 232, 44, 24).build());
		this.addRenderableWidget(Button.builder(Component.literal("播放并拱火"), button -> playSong())
			.bounds(x0 + 52, py + 232, 140, 24).build());
		this.addRenderableWidget(Button.builder(Component.literal(">"), button -> changeSong(1))
			.bounds(x0 + 200, py + 232, 44, 24).build());
	}

	private void changeSong(int delta) {
		this.songIndex = Math.floorMod(this.songIndex + delta, SONG_IDS.length);
		rememberedSongIndex = this.songIndex;
		this.musicStatus = "已选择 " + SONG_IDS[this.songIndex] + "，点击播放即拱火";
	}

	private void playSong() {
		PhoneClientNetworking.playSong(this.songIndex);
		this.musicStatus = "正在播放 " + SONG_IDS[this.songIndex] + "……";
	}

	// ------------------------------------------------------------------
	// 自定义猫 App
	// ------------------------------------------------------------------

	private void buildCatApp() {
		int px = panelX();
		int py = panelY();
		int x0 = px + CONTENT_X_OFFSET;
		int w = CONTENT_W;

		this.addRenderableWidget(Button.builder(Component.literal("<"), button -> openPage(AppPage.HOME))
			.bounds(px + 18, py + 32, 24, 18).build());
		this.addRenderableWidget(Button.builder(Component.literal("刷新"), button -> refreshCats())
			.bounds(px + 228, py + 32, 48, 18).build());

		this.prevCatButton = this.addRenderableWidget(Button.builder(Component.literal("<"), button -> changeCat(-1))
			.bounds(x0, py + 62, 24, 20).build());
		this.nextCatButton = this.addRenderableWidget(Button.builder(Component.literal(">"), button -> changeCat(1))
			.bounds(x0 + w - 24, py + 62, 24, 20).build());

		this.nameBox = new EditBox(this.font, x0, py + 118, w, 18, Component.literal("名字"));
		this.nameBox.setMaxLength(PhoneNetworking.MAX_NAME_LENGTH);
		this.nameBox.setValue(this.editingName);
		this.nameBox.setResponder(value -> this.editingName = value);
		this.addRenderableWidget(this.nameBox);

		this.levelBox = new EditBox(this.font, x0, py + 155, 80, 18, Component.literal("等级"));
		this.levelBox.setMaxLength(3);
		this.levelBox.setValue(this.editingLevel);
		this.levelBox.setResponder(value -> this.editingLevel = value);
		this.addRenderableWidget(this.levelBox);

		this.goodBox = new EditBox(this.font, x0 + 96, py + 155, w - 96, 18, Component.literal("好猫值"));
		this.goodBox.setMaxLength(3);
		this.goodBox.setValue(this.editingGood);
		this.goodBox.setResponder(value -> this.editingGood = value);
		this.addRenderableWidget(this.goodBox);

		this.tameButton = this.addRenderableWidget(Button.builder(tameLabel(), button -> toggleTamed())
			.bounds(x0, py + 182, w, 20).build());
		this.ownerButton = this.addRenderableWidget(Button.builder(ownerLabel(), button -> cycleOwner())
			.bounds(x0, py + 206, w, 20).build());
		this.saveButton = this.addRenderableWidget(Button.builder(Component.literal("保存修改"), button -> saveCat())
			.bounds(x0, py + 230, w, 20).build());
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
	}

	private Component tameLabel() {
		return Component.literal("驯服：" + (this.editingTamed ? "是" : "否"));
	}

	private Component ownerLabel() {
		String display = this.editingOwnerId.isEmpty()
			? "无"
			: (this.editingOwnerName.isEmpty() ? this.editingOwnerId : this.editingOwnerName);
		return Component.literal("所属玩家：" + display);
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

	private int panelX() {
		return (this.width - PHONE_W) / 2;
	}

	private int panelY() {
		return (this.height - PHONE_H) / 2;
	}

	private void drawPhoneShell(GuiGraphicsExtractor graphics) {
		int px = panelX();
		int py = panelY();
		int sx = px + 8;
		int sy = py + 8;
		int sw = PHONE_W - 16;
		int sh = PHONE_H - 16;

		// 外壳：深色描边 + 金属中框 + 圆角屏幕
		fillRounded(graphics, px - 4, py - 4, PHONE_W + 8, PHONE_H + 8, 25, COLOR_BEZEL);
		fillRounded(graphics, px, py, PHONE_W, PHONE_H, 22, COLOR_BODY);
		fillRounded(graphics, px + 2, py + 2, PHONE_W - 4, PHONE_H - 4, 20, COLOR_BODY_EDGE);
		fillRounded(graphics, sx, sy, sw, sh, 16, COLOR_WALLPAPER);

		// 状态栏：左侧系统时间，中间灵动岛，右侧信号与电量
		graphics.text(this.font, LocalTime.now().format(CLOCK_FORMAT), sx + 16, sy + 9, COLOR_STATUS_BAR);
		int barX = sx + sw - 62;
		int barBottom = sy + 17;
		for (int i = 0; i < 4; i++) {
			int barHeight = 3 + i * 2;
			graphics.fill(barX + i * 4, barBottom - barHeight, barX + i * 4 + 2, barBottom, COLOR_STATUS_BAR);
		}
		int batteryX = sx + sw - 30;
		int batteryY = sy + 9;
		fillRounded(graphics, batteryX, batteryY, 17, 9, 2, COLOR_STATUS_BAR);
		fillRounded(graphics, batteryX + 2, batteryY + 2, 13, 5, 1, COLOR_WALLPAPER);
		fillRounded(graphics, batteryX + 4, batteryY + 4, 10, 2, 1, COLOR_GOOD);
		graphics.fill(batteryX + 18, batteryY + 3, batteryX + 20, batteryY + 6, COLOR_STATUS_BAR);
		fillRounded(graphics, this.width / 2 - 33, sy + 5, 66, 15, 7, COLOR_BEZEL);
	}

	private void drawHomeScreen(GuiGraphicsExtractor graphics) {
		int px = panelX();
		int py = panelY();
		int iconSize = 58;
		int iconY = py + 104;
		int musicX = px + 70;
		int catX = px + 166;

		// 盖住 Button 的默认背景，重画成手机 App 图标
		graphics.fill(musicX, iconY, musicX + iconSize, iconY + iconSize, COLOR_WALLPAPER);
		graphics.fill(catX, iconY, catX + iconSize, iconY + iconSize, COLOR_WALLPAPER);

		fillRounded(graphics, musicX, iconY, iconSize, iconSize, 14, 0xFFE39B3A);
		fillRounded(graphics, musicX + 3, iconY + 3, iconSize - 6, 12, 6, 0x33FFFFFF);

		// 音乐 App 图标：白色双音符
		int white = 0xFFFFFFFF;
		graphics.fill(musicX + 16, iconY + 38, musicX + 24, iconY + 46, white);
		graphics.fill(musicX + 34, iconY + 34, musicX + 42, iconY + 42, white);
		graphics.fill(musicX + 21, iconY + 17, musicX + 24, iconY + 41, white);
		graphics.fill(musicX + 39, iconY + 13, musicX + 42, iconY + 37, white);
		graphics.fill(musicX + 21, iconY + 17, musicX + 42, iconY + 22, white);
		graphics.fill(musicX + 21, iconY + 28, musicX + 42, iconY + 32, white);

		fillRounded(graphics, catX, iconY, iconSize, iconSize, 14, 0xFF4D8DF7);
		fillRounded(graphics, catX + 3, iconY + 3, iconSize - 6, 12, 6, 0x33FFFFFF);

		// 自定义猫 App 图标：白色猫爪印
		int cx = catX + iconSize / 2;
		fillOval(graphics, cx, iconY + 38, 12, 9, white);
		fillOval(graphics, cx - 15, iconY + 25, 5, 6, white);
		fillOval(graphics, cx - 5, iconY + 19, 5, 6, white);
		fillOval(graphics, cx + 5, iconY + 19, 5, 6, white);
		fillOval(graphics, cx + 15, iconY + 25, 5, 6, white);

		graphics.centeredText(this.font, "老吴牌手机", this.width / 2, py + 54, COLOR_TITLE);
		graphics.centeredText(this.font, "LaoWu OS", this.width / 2, py + 69, COLOR_MUTED);
		graphics.centeredText(this.font, "老吴音频", musicX + iconSize / 2, iconY + iconSize + 9, COLOR_TEXT);
		graphics.centeredText(this.font, "自定义猫", catX + iconSize / 2, iconY + iconSize + 9, COLOR_TEXT);

		// 桌面分页圆点
		int dotsY = py + 252;
		for (int i = 0; i < 3; i++) {
			fillOval(graphics, this.width / 2 - 12 + i * 12, dotsY, i == 0 ? 3 : 2, i == 0 ? 3 : 2,
				i == 0 ? COLOR_TEXT : 0x66FFFFFF);
		}
		graphics.centeredText(this.font, "点击图标打开应用", this.width / 2, py + 286, COLOR_MUTED);
	}

	private void drawMusicApp(GuiGraphicsExtractor graphics) {
		int px = panelX();
		int py = panelY();
		int x0 = px + CONTENT_X_OFFSET;

		graphics.text(this.font, "老吴音频", px + 46, py + 37, COLOR_TITLE);
		graphics.text(this.font, "MUSIC", px + PHONE_W - 58, py + 37, COLOR_MUTED);

		// 正在播放卡片 + 跳动的均衡器
		int cardY = py + 66;
		fillRounded(graphics, x0, cardY, CONTENT_W, 122, 16, COLOR_CARD);
		fillRounded(graphics, x0 + 2, cardY + 2, CONTENT_W - 4, 118, 14, COLOR_CARD);
		graphics.fill(x0 + 16, cardY + 12, x0 + CONTENT_W - 16, cardY + 13, COLOR_CARD_EDGE);
		graphics.text(this.font, "NOW PLAYING", x0 + 18, cardY + 17, COLOR_MUTED);

		int[] baseHeights = {14, 26, 40, 22, 34, 48, 24, 38, 16};
		int barWidth = 8;
		int gap = 5;
		int total = baseHeights.length * barWidth + (baseHeights.length - 1) * gap;
		int startX = this.width / 2 - total / 2;
		int bottom = cardY + 104;
		int pulse = (int) ((System.currentTimeMillis() / 130L) % 3);
		for (int i = 0; i < baseHeights.length; i++) {
			int height = baseHeights[i] + ((i + pulse) % 3) * 3;
			int barY = bottom - height;
			int color = i % 2 == 0 ? COLOR_GOOD : COLOR_ACCENT;
			fillRounded(graphics, startX + i * (barWidth + gap), barY, barWidth, height, 3, color);
		}

		graphics.centeredText(this.font, "老吴音频  " + (this.songIndex + 1) + " / " + SONG_IDS.length,
			this.width / 2, py + 197, COLOR_TEXT);
		graphics.centeredText(this.font, SONG_IDS[this.songIndex], this.width / 2, py + 213, COLOR_ACCENT);
		graphics.centeredText(this.font, fit(this.musicStatus, CONTENT_W - 4), this.width / 2, py + 263, COLOR_MUTED);

		String[] lines = {
			"播放即拱火",
			"16 格内空闲、未配对的猫才能听见",
			"≥2 只：最近的两只对峙 5 秒后开战",
			"仅 1 只：须为已驯服或绝世好猫，",
			"单独对峙 5 秒后恢复普通",
			"两只已驯服的猫默认是朋友，不会互斗",
			"手机声音能让朋友临时反目"
		};
		int hintY = py + 284;
		for (int i = 0; i < lines.length; i++) {
			int color = i == 0 ? COLOR_MUTED : COLOR_TEXT;
			graphics.text(this.font, lines[i], x0, hintY + i * 12, color);
		}
	}

	private void drawCatApp(GuiGraphicsExtractor graphics) {
		int px = panelX();
		int py = panelY();
		int x0 = px + CONTENT_X_OFFSET;
		int w = CONTENT_W;

		graphics.text(this.font, "自定义猫", px + 46, py + 37, COLOR_TITLE);

		boolean hasCat = !this.cats.isEmpty();
		graphics.centeredText(this.font, hasCat ? (this.selectedCatIndex + 1) + " / " + this.cats.size() : "- / -",
			this.width / 2, py + 68, COLOR_TEXT);
		if (hasCat) {
			PhoneNetworking.CatEntry cat = this.cats.get(this.selectedCatIndex);
			String line = cat.displayName() + "  ·  " + cat.distance() + "格";
			graphics.centeredText(this.font, fit(line, CONTENT_W - 60), this.width / 2, py + 88, COLOR_TITLE);
		} else {
			graphics.centeredText(this.font, "附近没有可管理的猫", this.width / 2, py + 88, COLOR_MUTED);
		}

		graphics.text(this.font, "名字（留空 = 默认名）", x0, py + 106, COLOR_MUTED);
		graphics.text(this.font, "等级 (1-100)", x0, py + 143, COLOR_MUTED);
		graphics.text(this.font, "好猫值 (0-100)", x0 + 96, py + 143, COLOR_MUTED);

		graphics.centeredText(this.font, fit(this.status, w), this.width / 2, py + 262, this.statusColor);

		String[] lines = {
			"名字留空并保存：恢复默认名",
			"驯服：点击切换；主人为空时会设为当前玩家",
			"所属玩家：在 无 → 在线玩家 之间轮换",
			"所有修改由服务端校验并保存"
		};
		int hintY = py + 286;
		for (int i = 0; i < lines.length; i++) {
			graphics.text(this.font, lines[i], x0, hintY + i * 12, COLOR_MUTED);
		}
	}

	private void drawHomeIndicator(GuiGraphicsExtractor graphics) {
		int py = panelY();
		fillRounded(graphics, this.width / 2 - 44, py + PHONE_H - 16, 88, 4, 2, 0xAAFFFFFF);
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
