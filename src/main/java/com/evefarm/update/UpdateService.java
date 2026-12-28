package com.evefarm.update;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.util.AppInfo;
import com.evefarm.util.Http;
import com.evefarm.util.Json;
import com.evefarm.util.WebService;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.regex.Pattern;

public final class UpdateService {

    public static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/" + AppInfo.REPOSITORY + "/releases/latest";
    private static final Pattern VERSION_FORMAT = Pattern.compile("\\d{1,5}(\\.\\d{1,5}){0,3}");

    private final SettingsDao settingsDao;
    private final String latestReleaseApi;
    private final AppLayout layout;
    private final WebService gitHub = new WebService("GitHub", Http.FOLLOWING_REDIRECTS, Http.Limits.USUAL);

    public UpdateService(SettingsDao settingsDao) {
        this(settingsDao, LATEST_RELEASE_API, AppLayout.current().orElse(null));
    }

    UpdateService(SettingsDao settingsDao, String latestReleaseApi, AppLayout layout) {
        this.settingsDao = settingsDao;
        this.latestReleaseApi = latestReleaseApi;
        this.layout = layout;
    }

    public Optional<ReleaseInfo> findNewerRelease(String currentVersion) {
        HttpResponse<Http.Body> response = gitHub.ask(Http.request(latestReleaseApi)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .GET());
        if (response.statusCode() == 404) {
            return Optional.empty();
        }
        return parseRelease(Json.tree(gitHub.good(response).text(), "the latest release"), layout)
                .filter(release -> AppInfo.compareVersions(release.version(), currentVersion) > 0);
    }

    static Optional<ReleaseInfo> parseRelease(JsonNode release, AppLayout layout) {
        if (release.path("draft").asBoolean(false) || release.path("prerelease").asBoolean(false)) {
            return Optional.empty();
        }
        String tag = release.path("tag_name").asText("");
        String version = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
        if (!VERSION_FORMAT.matcher(version).matches()) {
            return Optional.empty();
        }
        String assetName = layout == null ? null : layout.assetName(version);
        JsonNode download = null;
        boolean signed = false;
        for (JsonNode asset : release.path("assets")) {
            String name = asset.path("name").asText("");
            if (name.equals(assetName)) {
                download = asset;
            } else if (name.equals(assetName + ".sig")) {
                signed = true;
            }
        }
        // GitHub answers with the newest name of the account, but our own address goes on working after a rename.
        String releases = AppInfo.HOME_PAGE + "/releases/";
        String file = releases + "download/" + tag + "/" + assetName;
        return Optional.of(new ReleaseInfo(
                version,
                release.path("body").asText(""),
                releases + "tag/" + tag,
                assetName,
                download == null ? null : file,
                download == null ? 0 : download.path("size").asLong(0),
                signed ? file + ".sig" : null));
    }

    public boolean isAutoCheckEnabled() {
        return !"false".equals(settingsDao.getOrDefault(SettingsDao.UPDATE_AUTO_CHECK, "true"));
    }

    public boolean isSkipped(ReleaseInfo release) {
        return release.version().equals(settingsDao.getOrDefault(SettingsDao.UPDATE_SKIPPED_VERSION, ""));
    }

    public void skip(ReleaseInfo release) {
        settingsDao.set(SettingsDao.UPDATE_SKIPPED_VERSION, release.version());
    }
}
