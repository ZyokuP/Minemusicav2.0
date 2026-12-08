package com.minemusica.config;

import net.minecraft.network.FriendlyByteBuf;

public class HudConfig {
    public boolean showHud = true;
    public String headerText = "Ahora estas escuchando";
    public int headerColor = 0xFFA1A1AA;
    public int titleColor = 0xFFFFFFFF;
    public int accentColor = 0xFF6366F1;
    public int bgColor = 0xCC12141A;
    public String itemId = "minecraft:music_disc_cat";
    public boolean useCustomImage = false;
    public String customImageName = "";
    public boolean spinIcon = true;

    // Posicion normalizada (0.0 a 1.0) para adaptarse a cualquier resolucion de pantalla
    public float posX = 0.97f;
    public float posY = 0.04f;
    public float scale = 1.0f;

    public HudConfig() {}

    public HudConfig copy() {
        HudConfig c = new HudConfig();
        c.showHud = this.showHud;
        c.headerText = this.headerText;
        c.headerColor = this.headerColor;
        c.titleColor = this.titleColor;
        c.accentColor = this.accentColor;
        c.bgColor = this.bgColor;
        c.itemId = this.itemId;
        c.useCustomImage = this.useCustomImage;
        c.customImageName = this.customImageName;
        c.spinIcon = this.spinIcon;
        c.posX = this.posX;
        c.posY = this.posY;
        c.scale = this.scale;
        return c;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(showHud);
        buf.writeUtf(headerText == null ? "" : headerText);
        buf.writeInt(headerColor);
        buf.writeInt(titleColor);
        buf.writeInt(accentColor);
        buf.writeInt(bgColor);
        buf.writeUtf(itemId == null ? "minecraft:music_disc_cat" : itemId);
        buf.writeBoolean(useCustomImage);
        buf.writeUtf(customImageName == null ? "" : customImageName);
        buf.writeBoolean(spinIcon);
        buf.writeFloat(posX);
        buf.writeFloat(posY);
        buf.writeFloat(scale);
    }

    public static HudConfig decode(FriendlyByteBuf buf) {
        HudConfig c = new HudConfig();
        c.showHud = buf.readBoolean();
        c.headerText = buf.readUtf();
        c.headerColor = buf.readInt();
        c.titleColor = buf.readInt();
        c.accentColor = buf.readInt();
        c.bgColor = buf.readInt();
        c.itemId = buf.readUtf();
        c.useCustomImage = buf.readBoolean();
        c.customImageName = buf.readUtf();
        c.spinIcon = buf.readBoolean();
        c.posX = buf.readFloat();
        c.posY = buf.readFloat();
        c.scale = buf.readFloat();
        return c;
    }
}
