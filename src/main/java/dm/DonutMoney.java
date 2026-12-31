package dm;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;

/** Type .dm in chat to open the menu. */
public final class DonutMoney implements ClientModInitializer {
    private boolean open;

    @Override
    public void onInitializeClient() {
        ClientSendMessageEvents.ALLOW_CHAT.register(msg -> {
            if (!msg.trim().equalsIgnoreCase(".dm")) return true;
            open = true; // open next tick, after the chat box has closed
            return false;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!open) return;
            open = false;
            mc.gui.setScreen(new MoneyScreen());
        });
    }
}
