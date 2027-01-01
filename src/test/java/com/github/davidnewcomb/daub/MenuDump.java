package com.github.davidnewcomb.daub;

import javax.swing.*;

/** Prints the View menu so its order, labels and accelerators can be checked. */
public class MenuDump {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Daub frame = new Daub();
            JMenuBar bar = frame.getJMenuBar();
            for (int m = 0; m < bar.getMenuCount(); m++) {
                JMenu menu = bar.getMenu(m);
                if (!menu.getText().equals("View")) continue;
                System.out.println("View");
                for (int i = 0; i < menu.getMenuComponentCount(); i++) {
                    java.awt.Component child = menu.getMenuComponent(i);
                    if (child instanceof JMenuItem mi) {
                        String kind = mi instanceof JRadioButtonMenuItem ? "( )"
                                : mi instanceof JCheckBoxMenuItem ? "[ ]" : "   ";
                        if (mi.isSelected()) kind = kind.replace(' ', '•').replace("( )", "(•)");
                        KeyStroke k = mi.getAccelerator();
                        System.out.printf("  %s %-18s %s%n", kind, mi.getText(),
                                k == null ? "" : k.toString().replace("meta", "⌘").replace(" pressed", " "));
                    } else {
                        System.out.println("  ─────────");
                    }
                }
            }
        });
        System.exit(0);
    }
}
