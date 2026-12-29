/* Stands in for the game in the emulator test: a small Windows program that proves it ran by writing a file. */
#include <windows.h>
#include <stdio.h>
int WINAPI WinMain(HINSTANCE a, HINSTANCE b, LPSTR c, int d) {
    char path[MAX_PATH]; GetModuleFileNameA(NULL, path, MAX_PATH);
    char *end = strrchr(path, '\\'); strcpy(end ? end + 1 : path, "it-ran.txt");
    FILE *f = fopen(path, "w"); if (f) { fprintf(f, "Windows program ran. Options: %s\n", c); fclose(f); }
    WNDCLASSA w = {0}; w.lpfnWndProc = DefWindowProcA; w.hInstance = a; w.lpszClassName = "game"; w.hbrBackground = CreateSolidBrush(RGB(20, 200, 90)); RegisterClassA(&w);
    HWND h = CreateWindowA("game", "Stand-in game", WS_POPUP | WS_VISIBLE, 0, 0, 1280, 720, NULL, NULL, a, NULL);
    f = fopen(path, "a"); if (f) { fprintf(f, "Window: %s\n", h ? "opened" : "failed"); fclose(f); }
    MSG m; while (GetMessageA(&m, NULL, 0, 0) > 0) { TranslateMessage(&m); DispatchMessageA(&m); }
    return 0;
}
