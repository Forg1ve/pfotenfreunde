package de.pfotenfreunde.tex;

import java.awt.image.BufferedImage;
import java.util.Map;

/** Pixel-Icons (16x16) für die Plugin-Items, als Zeichenraster definiert. */
public final class Icons {

    private Icons() {
    }

    public static final String[] LECKERLI = {
            "................",
            "................",
            "..oo........oo..",
            ".oLLo......oLLo.",
            ".oLLLo....oLLLo.",
            "..oLLLooooLLLo..",
            "...oLLLLLLLLo...",
            "...oLdLLLdLLo...",
            "...oLLLLLLLLo...",
            "...oLLLdLLLLo...",
            "..oLLLooooLLLo..",
            ".oLLLo....oLLLo.",
            ".oLLo......oLLo.",
            "..oo........oo..",
            "................",
            "................",
    };

    public static final String[] BALL = {
            "................",
            "................",
            ".....oooooo.....",
            "...ooYYYYYYoo...",
            "..oYYYYYYYYwYo..",
            "..oYYwwYYYwwYo..",
            ".oYYYYwwwwYYYYo.",
            ".oYYYYYYYYYYYYo.",
            ".oYYYYYYYYYYYYo.",
            ".oYYYYwwwwYYYYo.",
            "..ogYwwYYYwwYo..",
            "..oggYYYYYYYgo..",
            "...ooggggggoo...",
            ".....oooooo.....",
            "................",
            "................",
    };

    public static final String[] PFEIFE = {
            "................",
            "................",
            "................",
            "..........ccc...",
            ".........c...c..",
            ".........c...c..",
            "..oooooooooc....",
            ".oSSSSSSSSSo....",
            "oSHHHHHSSSSSo...",
            "oSSSSSSSSSSSSo..",
            "oSSSSSSddSSSSo..",
            ".oSSSSSddSSSo...",
            "..oSSSSSSSSo....",
            "...oooooooo.....",
            "................",
            "................",
    };

    public static final String[] BUERSTE = {
            "................",
            "................",
            "...bbbbbbbbbb...",
            "...bbbbbbbbbb...",
            "...bbbbbbbbbb...",
            "..oWWWWWWWWWWo..",
            "..oWHHHHHHHHWo..",
            "..oWWWWWWWWWWo..",
            "...ooooWWoooo...",
            "......oWWo......",
            "......oWWo......",
            "......oWWo......",
            "......oWHo......",
            "......oWWo......",
            ".......oo.......",
            "................",
    };

    public static final String[] HERZ = {
            "................",
            "................",
            "...ooo....ooo...",
            "..oRRRo..oRRRo..",
            ".oRwwRRooRRRRRo.",
            ".oRwRRRRRRRRRRo.",
            ".oRRRRRRRRRRRRo.",
            ".oRRRRRRRRRRRRo.",
            "..oRRRRRRRRRRo..",
            "...oRRRRRRRRo...",
            "....oRRRRRRo....",
            ".....oRRRRo.....",
            "......oRRo......",
            ".......oo.......",
            "................",
            "................",
    };

    public static final String[] VERTRAG = {
            "................",
            "..oooooooooooo..",
            ".oPPPPPPPPPPPPo.",
            "..oPPPPPPPPPPo..",
            "..oPkkkkkkkkPo..",
            "..oPPPPPPPPPPo..",
            "..oPkkkkkkkPPo..",
            "..oPPPPPPPPPPo..",
            "..oPkkkkkkkkPo..",
            "..oPPPPPPPPPPo..",
            "..oPkkkPPPRRPo..",
            "..oPPPPPPRRRRo..",
            "..oPPPPPPRRRRo..",
            ".oPPPPPPPPRRPPo.",
            "..oooooooooooo..",
            "................",
    };

    private static final Map<Character, Integer> PALETTE = Map.ofEntries(
            Map.entry('o', 0x3A2416),
            Map.entry('L', 0xC88B4A),
            Map.entry('d', 0x8E5A2A),
            Map.entry('Y', 0xC9E34B),
            Map.entry('w', 0xF4F7E6),
            Map.entry('g', 0x8EA932),
            Map.entry('S', 0xC7CDD6),
            Map.entry('H', 0xF2F6FA),
            Map.entry('c', 0xC0392B),
            Map.entry('b', 0x7A5232),
            Map.entry('W', 0xA0663A),
            Map.entry('R', 0xE8475B),
            Map.entry('P', 0xEBD9AE),
            Map.entry('k', 0x8A7350)
    );

    public static BufferedImage draw(String[] rows) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                char ch = rows[y].charAt(x);
                Integer c = PALETTE.get(ch);
                if (c != null) img.setRGB(x, y, 0xFF000000 | c);
            }
        }
        return img;
    }
}
