# Clean Next Run Feature

## Overview
The "Clean next run..." feature allows you to launch GAMA with a fresh workspace to clear stale Eclipse preferences and metadata.

## How to Use

1. **Select "Clean next run..."** from the Run GAMA menu:
   - Navigate to `Run GAMA > Clean next run...`
   - This sets a flag to use a clean workspace on the next launch

2. **Configure and Launch**:
   - The launch configuration dialog will open
   - Configure your launch settings as needed
   - Click "Run" or "Debug"

3. **What Happens**:
   - GAMA launches with a unique temporary workspace (e.g., `gama-clean-1734282000000`)
   - The workspace is automatically cleaned (no stale preferences)
   - After launch, the clean flag is cleared for future launches

## Use Cases

- **Fix UI issues**: When the GAMA UI shows unexpected behavior due to stale preferences
- **Test fresh start**: Verify GAMA works correctly with clean preferences
- **Debug preference-related bugs**: Isolate issues caused by corrupted preferences

## Technical Details

- The clean workspace is created as a sibling directory to your workspace: `../gama-clean-<timestamp>`
- The flag is stored in Eclipse workspace preferences and automatically cleared after use
- Normal launches continue to use the shared `gama-runtime-*` workspace

## Manual Alternative

If you prefer to manually create a clean workspace:

1. Go to `Run > Run Configurations...`
2. Select your GAMA launch configuration
3. In the **Main** tab, set **Working directory** to a unique temporary path
4. Or add to VM arguments: `-data /path/to/unique/temp/workspace`
