package net.enterenn.skyland;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(Skyland.MOD_ID)
public class Skyland {
    public static final String MOD_ID = "skyland";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Skyland() {
        LOGGER.info("Skyland Loaded!");
    }
}
