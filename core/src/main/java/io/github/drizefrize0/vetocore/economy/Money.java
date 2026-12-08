package io.github.drizefrize0.vetocore.economy;

import java.lang.reflect.Method;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Talks to the server's economy (EssentialsX through VaultUnlocked) without a compile-time
 * dependency on Vault: the Vault Economy interface is found by name at runtime.
 * Must be called on the main thread.
 */
public final class Money {

    private final Object economy;
    private final Method has;
    private final Method withdraw;
    private final Method deposit;
    private final Method success;
    private final Method balance;

    private Money(Object economy) throws ReflectiveOperationException {
        Class<?> type = Class.forName("net.milkbowl.vault.economy.Economy");
        this.economy = economy;
        this.has = type.getMethod("has", OfflinePlayer.class, double.class);
        this.withdraw = type.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
        this.deposit = type.getMethod("depositPlayer", OfflinePlayer.class, double.class);
        this.balance = type.getMethod("getBalance", OfflinePlayer.class);
        this.success = Class.forName("net.milkbowl.vault.economy.EconomyResponse").getMethod("transactionSuccess");
    }

    /** Null when no Vault economy is installed. */
    public static Money find() {
        try {
            Class<?> type = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(type);
            return rsp == null ? null : new Money(rsp.getProvider());
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    public boolean has(OfflinePlayer player, double amount) {
        try {
            return (boolean) has.invoke(economy, player, amount);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** Takes money. False (and nothing taken) if they can't afford it. */
    public boolean take(OfflinePlayer player, double amount) {
        try {
            return has(player, amount) && (boolean) success.invoke(withdraw.invoke(economy, player, amount));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** The player's balance, 0 if the economy can't say. */
    public double balance(OfflinePlayer player) {
        try {
            return (double) balance.invoke(economy, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    public boolean give(OfflinePlayer player, double amount) {
        try {
            return (boolean) success.invoke(deposit.invoke(economy, player, amount));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
