# Update Finder

A native Android app that searches public GitHub repositories by application/project name and displays recent GitHub releases, version tags, release dates, and APK assets when maintainers publish them.

## Build

The GitHub Actions workflow builds a debug APK on pushes to the default branch and on manual workflow dispatch.

1. Open the **Actions** tab.
2. Select **Build Android APK**.
3. Open the successful run.
4. Download the **Update-Finder-debug-apk** artifact.

## Scope and limitations

- Searches public GitHub repositories using the GitHub Search API.
- Checks release information for matching repositories.
- Shows APK download links only when a repository release includes an APK asset.
- Does not monitor Google Play, F-Droid, vendor websites, private repositories, or apps without a public GitHub repository.
- Search results are candidate repositories; verify the publisher and project before downloading anything.
- Unauthenticated GitHub API rate limits apply.

## Project

- Package: `com.idirish25.updatefinder`
- Minimum Android: API 23
- Target Android: API 35
