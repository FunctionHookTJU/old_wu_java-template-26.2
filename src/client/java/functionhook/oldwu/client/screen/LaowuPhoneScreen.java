package functionhook.oldwu.client.screen;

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
 * “老吴牌手机”界面：左侧选择老吴音频并播放（播放即拱火），右侧查看/编辑附近猫的属性。
 *
 * <p>界面只展示服务端发来的快照；所有实际修改都由服务端校验后执行并回发新快照。
 */
public class LaowuPhoneScreen extends Screen {
	private static final int PANEL_W = 352;
	private static final int PANEL_H = 248;
	private static final int COLOR_BORDER = 0xFF8AAE2A;
	private static final int COLOR_PANEL = 0xF0121810;
	private static final int COLOR_CARD = 0xFF1B2319;
	private static final int COLOR_TITLE = 0xFFD7F58C;
	private static final int COLOR_TEXT = 0xFFE6EAD9;
	private static final int COLOR_MUTED = 0xFF9AA58A;
	private static final int COLOR_GOOD = 0xFF9BD770;
	private static final int COLOR_BAD = 0xFFFF8E7A;

	private static final String[] SONG_IDS = {
		"laowu_1_1", "laowu_1_2", "laowu_1_3", "laowu_1_4", "laowu_1_5",
		"laowu_2_1", "laowu_2_2", "laowu_2_3", "laowu_2_4", "laowu_2_5",
		"laowu_2_6", "laowu_2_7", "laowu_2_8", "laowu_2_9",
		"laowu_3_1", "laowu_3_2", "laowu_3_3", "laowu_3_4", "laowu_3_5"
	};

	/** 界面关闭再打开时记住上次选中的音频。 */
	private static int rememberedSongIndex = 0;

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

		int px = (this.width - PANEL_W) / 2;
		int py = (this.height - PANEL_H) / 2;
		int leftX = px + 14;
		int leftW = 152;
		int rightX = px + 188;
		int rightW = 150;

		this.addRenderableWidget(Button.builder(Component.literal("<"), button -> changeSong(-1))
			.bounds(leftX, py + 44, 26, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal(">"), button -> changeSong(1))
			.bounds(leftX + leftW - 26, py + 44, 26, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("播放并拱火"), button -> playSong())
			.bounds(leftX, py + 83, leftW, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("刷新猫列表"), button -> refreshCats())
			.bounds(leftX, py + 196, leftW, 20).build());

		this.prevCatButton = this.addRenderableWidget(Button.builder(Component.literal("<"), button -> changeCat(-1))
			.bounds(rightX, py + 44, 24, 20).build());
		this.nextCatButton = this.addRenderableWidget(Button.builder(Component.literal(">"), button -> changeCat(1))
			.bounds(rightX + rightW - 24, py + 44, 24, 20).build());

		this.nameBox = new EditBox(this.font, rightX, py + 95, rightW, 18, Component.literal("名字"));
		this.nameBox.setMaxLength(PhoneNetworking.MAX_NAME_LENGTH);
		this.nameBox.setValue(this.editingName);
		this.nameBox.setResponder(value -> this.editingName = value);
		this.addRenderableWidget(this.nameBox);

		this.levelBox = new EditBox(this.font, rightX, py + 128, 62, 18, Component.literal("等级"));
		this.levelBox.setMaxLength(3);
		this.levelBox.setValue(this.editingLevel);
		this.levelBox.setResponder(value -> this.editingLevel = value);
		this.addRenderableWidget(this.levelBox);

		this.goodBox = new EditBox(this.font, rightX + 80, py + 128, rightW - 80, 18, Component.literal("好猫值"));
		this.goodBox.setMaxLength(3);
		this.goodBox.setValue(this.editingGood);
		this.goodBox.setResponder(value -> this.editingGood = value);
		this.addRenderableWidget(this.goodBox);

		this.tameButton = this.addRenderableWidget(Button.builder(tameLabel(), button -> toggleTamed())
			.bounds(rightX, py + 152, rightW, 20).build());
		this.ownerButton = this.addRenderableWidget(Button.builder(ownerLabel(), button -> cycleOwner())
			.bounds(rightX, py + 175, rightW, 20).build());
		this.saveButton = this.addRenderableWidget(Button.builder(Component.literal("保存修改"), button -> saveCat())
			.bounds(rightX, py + 198, rightW, 20).build());

		syncWidgetStates();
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

	private void changeSong(int delta) {
		this.songIndex = Math.floorMod(this.songIndex + delta, SONG_IDS.length);
		rememberedSongIndex = this.songIndex;
	}

	private void playSong() {
		PhoneClientNetworking.playSong(this.songIndex);
		this.status = "正在播放 " + SONG_IDS[this.songIndex] + "……";
		this.statusColor = COLOR_GOOD;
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

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int px = (this.width - PANEL_W) / 2;
		int py = (this.height - PANEL_H) / 2;

		// 手机外壳 + 内屏
		graphics.fill(px - 3, py - 3, px + PANEL_W + 3, py + PANEL_H + 3, COLOR_BORDER);
		graphics.fill(px, py, px + PANEL_W, py + PANEL_H, COLOR_PANEL);
		graphics.fill(px + 8, py + 26, px + 174, py + PANEL_H - 22, COLOR_CARD);
		graphics.fill(px + 180, py + 26, px + PANEL_W - 8, py + PANEL_H - 22, COLOR_CARD);
		graphics.fill(px + 176, py + 30, px + 178, py + PANEL_H - 28, COLOR_BORDER);

		graphics.centeredText(this.font, this.title, this.width / 2, py + 9, COLOR_TITLE);
		graphics.fill(px + 14, py + 24, px + PANEL_W - 14, py + 25, COLOR_BORDER);

		int leftX = px + 14;
		int rightX = px + 188;
		int rightW = 150;

		// 左列：音频素材选择
		graphics.text(this.font, "音频素材", leftX, py + 31, COLOR_MUTED);
		graphics.centeredText(this.font, "音频 " + (this.songIndex + 1) + "/" + SONG_IDS.length,
			leftX + 76, py + 50, COLOR_TEXT);
		graphics.text(this.font, SONG_IDS[this.songIndex], leftX + 4, py + 69, COLOR_TITLE);

		graphics.text(this.font, "拱火规则", leftX + 2, py + 114, COLOR_MUTED);
		graphics.text(this.font, "≥2 只空闲猫：最近的", leftX + 2, py + 126, COLOR_TEXT);
		graphics.text(this.font, "两只对峙 5 秒后开战。", leftX + 2, py + 137, COLOR_TEXT);
		graphics.text(this.font, "仅 1 只：须为已驯服", leftX + 2, py + 148, COLOR_TEXT);
		graphics.text(this.font, "或绝世好猫，单独对峙", leftX + 2, py + 159, COLOR_TEXT);
		graphics.text(this.font, "5 秒后回到普通。", leftX + 2, py + 170, COLOR_TEXT);

		// 右列：自定义猫
		boolean hasCat = !this.cats.isEmpty();
		graphics.text(this.font, "自定义猫 " + this.cats.size() + " 只", rightX, py + 31, COLOR_MUTED);
		graphics.centeredText(this.font, hasCat ? (this.selectedCatIndex + 1) + "/" + this.cats.size() : "-/-",
			rightX + rightW / 2, py + 50, COLOR_TEXT);
		if (hasCat) {
			PhoneNetworking.CatEntry cat = this.cats.get(this.selectedCatIndex);
			String line = cat.displayName() + "  " + cat.distance() + "格";
			graphics.text(this.font, fit(line, rightW - 8), rightX + 4, py + 69, COLOR_TITLE);
		} else {
			graphics.centeredText(this.font, "未找到附近的猫", rightX + rightW / 2, py + 69, COLOR_MUTED);
		}

		graphics.text(this.font, "名字（留空 = 默认名）", rightX, py + 85, COLOR_MUTED);
		graphics.text(this.font, "等级", rightX, py + 118, COLOR_MUTED);
		graphics.text(this.font, "好猫值", rightX + 80, py + 118, COLOR_MUTED);

		graphics.centeredText(this.font, fit(this.status, PANEL_W - 28), this.width / 2,
			py + PANEL_H - 17, this.statusColor);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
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

	private record OwnerOption(String id, String name) {
	}
}
