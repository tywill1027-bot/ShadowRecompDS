package io.github.shadowrecompds;

/**
 * The story route chart, as the game lays it out (grid at 0x527A48 in default.xbe):
 * six levels of up to five stages, each stage leading to the stages next to it on the
 * following level (the game's own route lines run from column c to columns c-1, c, c+1).
 */
final class StoryRoute {

    static final int LEVELS = 6;
    static final int COLUMNS = 5;
    static final int LAST_STORY = 700;

    /** Stage ID at [level][column], 0 where there's no stage. */
    static final int[][] GRID = {
        { 0, 0, 100, 0, 0 },
        { 0, 200, 201, 202, 0 },
        { 0, 300, 301, 302, 0 },
        { 400, 401, 402, 403, 404 },
        { 500, 501, 502, 503, 504 },
        { 600, 601, 602, 603, 604 },
    };

    private StoryRoute() {}

    static String name(int stageId) {
        switch (stageId) {
            case 100: return "Westopolis";
            case 200: return "Digital Circuit";
            case 201: return "Glyphic Canyon";
            case 202: return "Lethal Highway";
            case 300: return "Cryptic Castle";
            case 301: return "Prison Island";
            case 302: return "Circus Park";
            case 400: return "Central City";
            case 401: return "The Doom";
            case 402: return "Sky Troops";
            case 403: return "Mad Matrix";
            case 404: return "Death Ruins";
            case 500: return "The ARK";
            case 501: return "Air Fleet";
            case 502: return "Iron Jungle";
            case 503: return "Space Gadget";
            case 504: return "Lost Impact";
            case 600: return "GUN Fortress";
            case 601: return "Black Comet";
            case 602: return "Lava Shelter";
            case 603: return "Cosmic Fall";
            case 604: return "Final Haunt";
            case 700: return "The Last Way";
            default: return isBoss(stageId) ? "Boss" : "Stage " + stageId;
        }
    }

    /** Boss stages carry a non-zero tens digit (210, 310, 410...). */
    static boolean isBoss(int stageId) {
        return (stageId % 100) / 10 != 0;
    }

    static int level(int stageId) {
        return stageId / 100 - 1;
    }

    static int column(int stageId) {
        int level = level(stageId);
        if (level < 0 || level >= LEVELS) {
            return -1;
        }
        for (int c = 0; c < COLUMNS; c++) {
            if (GRID[level][c] == stageId) {
                return c;
            }
        }
        return -1;
    }

    static boolean onChart(int stageId) {
        return column(stageId) >= 0;
    }
}
