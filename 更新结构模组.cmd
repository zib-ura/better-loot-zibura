@echo off
cd /d "%~dp0"
python "tools\update_structure.py" %*
pause
