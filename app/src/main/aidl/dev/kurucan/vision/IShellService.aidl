package dev.kurucan.vision;

import android.view.Surface;

interface IShellService {
    // Fixed transaction code Shizuku uses to destroy the service.
    void destroy() = 16777114;

    int createDisplay(String name, int width, int height, int dpi, in Surface surface) = 1;
    void resizeDisplay(int displayId, int width, int height, int dpi) = 2;
    void setSurface(int displayId, in Surface surface) = 3;
    void releaseDisplay(int displayId) = 4;

    /** null on success, otherwise an error message. */
    String launch(int displayId, String component) = 5;
    /** 1: an app is on the display, 0: empty, -1: unknown. */
    int hasContent(int displayId) = 6;

    oneway void touch(int displayId, int action, float x, float y, long downTime) = 7;
    oneway void scroll(int displayId, float x, float y, float h, float v) = 8;
    oneway void key(int displayId, int action, int keyCode, int metaState) = 9;
    int createDesktopDisplay(in Surface surface) = 10;
    String desktopTasks(int displayId) = 11;
    oneway void mouse(int displayId, int action, float x, float y, int buttons, int changed, long downTime) = 12;
    String launchChat(int displayId, String packageName) = 13;
    String launchSearch(int displayId, String packageName, String query) = 14;
}
