package com.floyd.core.permission;

import com.floyd.core.BaseTest;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.springframework.stereotype.Component;

/**
 * @author floyd
 */
@Component
public class DemoCommandExecutor extends BaseTest implements CommandExecutor {


    @Override
    @RequiredPermission("floyd-plugin.demo")
    public boolean onCommand(CommandSender player, Command command,
                             String label, String[] args) {
        System.out.println("Execute demo command");
        return true;
    }
}
