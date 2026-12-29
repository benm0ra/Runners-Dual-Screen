/* Stands in for the game in the emulator test: a small Windows program that proves it ran by writing a file. */
#include <windows.h>
#include <stdio.h>
int WINAPI WinMain(HINSTANCE a, HINSTANCE b, LPSTR c, int d) {
    char path[MAX_PATH]; GetModuleFileNameA(NULL, path, MAX_PATH);
    char *end = strrchr(path, '\\'); strcpy(end ? end + 1 : path, "it-ran.txt");
    FILE *f = fopen(path, "w"); if (f) { fprintf(f, "Windows program ran. Options: %s\n", c); fclose(f); }
    Sleep(600000); return 0;
}
