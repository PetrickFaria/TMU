package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Prices;
import io.github.petrickfaria.tmu.TmuMenu;
import net.minecraft.client.Minecraft;

public final class ClientPackets {
    private ClientPackets() {}
    public static void receivePrices(Packets.PriceSheet sheet) { TmuTooltips.setPrices(sheet.prices()); }
    public static void receiveBalance(long amount) { CrystalEffects.motion.setBalance(amount); }
    public static void receiveStrike(Packets.ArcaneStrike strike) { ArcaneBoltRenderer.receive(strike); }
    public static void receive(Packets.Snapshot update) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof TmuMenu menu && menu.containerId == update.menuId()
                && menu.snapshot(update)) {
            receiveBalance(Prices.wholeTmu(update.balance()));
        }
    }
}
