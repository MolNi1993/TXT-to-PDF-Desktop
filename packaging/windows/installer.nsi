; Installer for the current user, no administrator rights needed
Unicode true
!include "MUI2.nsh"
!include "x64.nsh"
!include "WinVer.nsh"
!include "LogicLib.nsh"

!define APP "TXT to PDF Desktop"
!define EXE "TXT-to-PDF-Desktop.exe"
!define UNINSTALL_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\TXT-to-PDF-Desktop"

Name "${APP}"
OutFile "${OUTPUT}"
InstallDir "$LOCALAPPDATA\Programs\${APP}"
InstallDirRegKey HKCU "${UNINSTALL_KEY}" "InstallLocation"
RequestExecutionLevel user
SetCompressor /SOLID lzma
ManifestDPIAware true
BrandingText "${APP} ${VERSION}"

VIProductVersion "${VERSION}.0.0"
VIAddVersionKey "ProductName" "${APP}"
VIAddVersionKey "ProductVersion" "${VERSION}"
VIAddVersionKey "FileVersion" "${VERSION}"
VIAddVersionKey "FileDescription" "${APP} Setup"
VIAddVersionKey "LegalCopyright" "Apache License 2.0"

!define MUI_ICON "${ICON}"
!define MUI_UNICON "${ICON}"
!define MUI_ABORTWARNING
!define MUI_COMPONENTSPAGE_NODESC
!define MUI_WELCOMEFINISHPAGE_BITMAP "${SIDEIMAGE}"
!define MUI_WELCOMEFINISHPAGE_BITMAP_STRETCH AspectFitHeight
!define MUI_FINISHPAGE_RUN "$INSTDIR\${EXE}"

!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_COMPONENTS
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES

; Follows the language of Windows; English if the language is not in the list
!insertmacro MUI_LANGUAGE "English"
!insertmacro MUI_LANGUAGE "German"
!insertmacro MUI_LANGUAGE "French"
!insertmacro MUI_LANGUAGE "Spanish"
!insertmacro MUI_LANGUAGE "PortugueseBR"
!insertmacro MUI_LANGUAGE "Russian"
!insertmacro MUI_LANGUAGE "SimpChinese"
!insertmacro MUI_LANGUAGE "Arabic"

LangString SHORTCUT_DESKTOP ${LANG_ENGLISH} "Desktop shortcut"
LangString SHORTCUT_DESKTOP ${LANG_GERMAN} "Desktop-Verknüpfung"
LangString SHORTCUT_DESKTOP ${LANG_FRENCH} "Raccourci sur le bureau"
LangString SHORTCUT_DESKTOP ${LANG_SPANISH} "Acceso directo en el escritorio"
LangString SHORTCUT_DESKTOP ${LANG_PORTUGUESEBR} "Atalho na área de trabalho"
LangString SHORTCUT_DESKTOP ${LANG_RUSSIAN} "Ярлык на рабочем столе"
LangString SHORTCUT_DESKTOP ${LANG_SIMPCHINESE} "桌面快捷方式"
LangString SHORTCUT_DESKTOP ${LANG_ARABIC} "اختصار على سطح المكتب"

LangString NEEDS_X64 ${LANG_ENGLISH} "This program needs a 64-bit version of Windows 10 or 11."
LangString NEEDS_X64 ${LANG_GERMAN} "Dieses Programm benötigt eine 64-Bit-Version von Windows 10 oder 11."
LangString NEEDS_X64 ${LANG_FRENCH} "Ce programme nécessite une version 64 bits de Windows 10 ou 11."
LangString NEEDS_X64 ${LANG_SPANISH} "Este programa necesita una versión de 64 bits de Windows 10 u 11."
LangString NEEDS_X64 ${LANG_PORTUGUESEBR} "Este programa precisa de uma versão de 64 bits do Windows 10 ou 11."
LangString NEEDS_X64 ${LANG_RUSSIAN} "Для этой программы нужна 64-разрядная версия Windows 10 или 11."
LangString NEEDS_X64 ${LANG_SIMPCHINESE} "此程序需要 64 位的 Windows 10 或 11。"
LangString NEEDS_X64 ${LANG_ARABIC} "يحتاج هذا البرنامج إلى إصدار 64 بت من Windows 10 أو 11."

LangString STILL_OPEN ${LANG_ENGLISH} "${APP} is still open. Please close it and try again."
LangString STILL_OPEN ${LANG_GERMAN} "${APP} ist noch geöffnet. Bitte das Programm schließen und es erneut versuchen."
LangString STILL_OPEN ${LANG_FRENCH} "${APP} est encore ouvert. Fermez le programme et réessayez."
LangString STILL_OPEN ${LANG_SPANISH} "${APP} todavía está abierto. Ciérralo e inténtalo de nuevo."
LangString STILL_OPEN ${LANG_PORTUGUESEBR} "${APP} ainda está aberto. Feche-o e tente novamente."
LangString STILL_OPEN ${LANG_RUSSIAN} "Программа ${APP} ещё открыта. Закройте её и повторите попытку."
LangString STILL_OPEN ${LANG_SIMPCHINESE} "${APP} 仍在运行。请关闭后重试。"
LangString STILL_OPEN ${LANG_ARABIC} "لا يزال ${APP} مفتوحًا. يُرجى إغلاقه والمحاولة مرة أخرى."

; A running program keeps its start file locked
!macro CHECK_CLOSED UN
Function ${UN}CheckClosed
  retry:
  IfFileExists "$INSTDIR\${EXE}" 0 closed
  ClearErrors
  FileOpen $0 "$INSTDIR\${EXE}" a
  IfErrors 0 free
    MessageBox MB_RETRYCANCEL|MB_ICONEXCLAMATION "$(STILL_OPEN)" /SD IDCANCEL IDRETRY retry
    Abort
  free:
  FileClose $0
  closed:
FunctionEnd
!macroend
!insertmacro CHECK_CLOSED ""
!insertmacro CHECK_CLOSED "un."

Function .onInit
  ${IfNot} ${RunningX64}
  ${OrIfNot} ${AtLeastWin10}
    MessageBox MB_OK|MB_ICONSTOP "$(NEEDS_X64)" /SD IDOK
    Abort
  ${EndIf}
FunctionEnd

Section "${APP}" SecMain
  SectionIn RO
  Call CheckClosed
  ; Remove the files of an older version, but never folders of something else
  ${If} ${FileExists} "$INSTDIR\${EXE}"
    RMDir /r "$INSTDIR\app"
    RMDir /r "$INSTDIR\runtime"
  ${EndIf}
  SetOutPath "$INSTDIR"
  File /r "${SOURCE}/*"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  CreateShortcut "$SMPROGRAMS\${APP}.lnk" "$INSTDIR\${EXE}"

  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayName" "${APP}"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayIcon" "$INSTDIR\${EXE}"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegStr HKCU "${UNINSTALL_KEY}" "QuietUninstallString" '"$INSTDIR\Uninstall.exe" /S'
  WriteRegDWORD HKCU "${UNINSTALL_KEY}" "NoModify" 1
  WriteRegDWORD HKCU "${UNINSTALL_KEY}" "NoRepair" 1
  SectionGetSize ${SecMain} $0
  WriteRegDWORD HKCU "${UNINSTALL_KEY}" "EstimatedSize" $0
SectionEnd

Section /o "$(SHORTCUT_DESKTOP)" SecDesktop
  CreateShortcut "$DESKTOP\${APP}.lnk" "$INSTDIR\${EXE}"
SectionEnd

Section "Uninstall"
  Call un.CheckClosed
  RMDir /r "$INSTDIR\app"
  RMDir /r "$INSTDIR\runtime"
  Delete "$INSTDIR\${EXE}"
  Delete "$INSTDIR\LICENSE"
  Delete "$INSTDIR\NOTICE"
  Delete "$INSTDIR\THIRD-PARTY-NOTICES.md"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
  Delete "$SMPROGRAMS\${APP}.lnk"
  Delete "$DESKTOP\${APP}.lnk"
  DeleteRegKey HKCU "${UNINSTALL_KEY}"
SectionEnd
