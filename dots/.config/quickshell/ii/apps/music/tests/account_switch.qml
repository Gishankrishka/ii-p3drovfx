//@ pragma UseQApplication
//@ pragma Env QS_NO_RELOAD_POPUP=1
import QtQuick
import QtQuick.Controls

// Tests the brand account parsing logic (mirrors WebSession.parseAccounts).
// Pure QML/JavaScript: no backend, no network, no qs.music dependency.
ApplicationWindow {
    visible: true
    width: 100
    height: 100
    property var accountsResult: null

    function parseAccounts(data) {
        function accountNode(node, authUser, active) {
            var name = "";
            var handle = "";
            var photoUrl = "";
            var id = "";

            if (node.accountName && node.accountName.runs && node.accountName.runs.length)
                name = node.accountName.runs[0].text || "";
            else if (node.accountName && node.accountName.text && node.accountName.text.length)
                name = node.accountName.text[0];
            else if (node.title && node.title.runs && node.title.runs.length)
                name = node.title.runs[0].text || "";
            else if (node.title && node.title.text && node.title.text.length)
                name = node.title.text[0];

            if (node.channelHandle && node.channelHandle.runs && node.channelHandle.runs.length)
                handle = node.channelHandle.runs[0].text || "";
            else if (node.channelHandle && node.channelHandle.text && node.channelHandle.text.length)
                handle = node.channelHandle.text[0];
            else if (node.subtitle && node.subtitle.runs && node.subtitle.runs.length)
                handle = node.subtitle.runs[0].text || "";
            else if (node.subtitle && node.subtitle.text && node.subtitle.text.length)
                handle = node.subtitle.text[0];

            if (node.accountPhoto && node.accountPhoto.thumbnails && node.accountPhoto.thumbnails.length)
                photoUrl = node.accountPhoto.thumbnails[node.accountPhoto.thumbnails.length - 1].url || "";
            else if (node.thumbnail && node.thumbnail.thumbnails && node.thumbnail.thumbnails.length)
                photoUrl = node.thumbnail.thumbnails[node.thumbnail.thumbnails.length - 1].url || "";

            id = node.browseId || "";
            if (!id) id = node.channelId || "";

            return {id: id, name: name, handle: handle, photoUrl: photoUrl,
                    active: active, authUser: authUser};
        }

        var active = null;
        // Navigate contents.twoColumnBrowseResultsRenderer.tabs[].tabRenderer.content.sectionListRenderer.contents[].itemSectionRenderer.contents[]
        try {
            active = data.contents.twoColumnBrowseResultsRenderer.tabs[0].tabRenderer.content.sectionListRenderer.contents[0].itemSectionRenderer.contents;
        } catch (e) {
            throw new Error("web_session_unavailable");
        }

        var activeNode = null;
        var activeId = "";
        for (var i = 0; i < active.length; i++) {
            var entry = active[i];
            if (entry.activeAccountHeaderRenderer) {
                activeNode = entry.activeAccountHeaderRenderer;
                break;
            }
        }
        if (!activeNode) throw new Error("web_session_unavailable");

        activeId = activeNode.browseId || activeNode.channelId || "";

        var out = [];
        out.push(accountNode(activeNode, "0", true));

        var index = 1;
        for (var i = 0; i < active.length; i++) {
            var entry = active[i];
            if (!entry.switchAccountItemRenderer) continue;
            var node = entry.switchAccountItemRenderer;
            var id = node.browseId || node.channelId || "";
            if (id && id !== activeId) {
                out.push(accountNode(node, String(index), false));
                index++;
            }
        }

        return {accounts: out, active: activeId};
    }

    Component.onCompleted: {
        // ── 1. main + two brand accounts ──────────────────────────────
        var data1 = {
            contents: {
                twoColumnBrowseResultsRenderer: {
                    tabs: [{
                        tabRenderer: {
                            content: {
                                sectionListRenderer: {
                                    contents: [{
                                        itemSectionRenderer: {
                                            contents: [
                                                {activeAccountHeaderRenderer: {
                                                    accountName: {runs: [{text: "Krish G"}]},
                                                    channelHandle: {runs: [{text: "@krishg"}]},
                                                    accountPhoto: {thumbnails: [{url: "https://photo/main.jpg"}]},
                                                    browseId: "UCmainid", channelId: "UCmainid"
                                                }},
                                                {switchAccountItemRenderer: {
                                                    title: {runs: [{text: "Brand Music"}]},
                                                    subtitle: {runs: [{text: "@brandmusic"}]},
                                                    thumbnail: {thumbnails: [{url: "https://photo/brand.jpg"}]},
                                                    browseId: "UCbrandid", channelId: "UCbrandid"
                                                }},
                                                {switchAccountItemRenderer: {
                                                    title: {runs: [{text: "Dev Brand"}]},
                                                    subtitle: {runs: [{text: "@devbrand"}]},
                                                    thumbnail: {thumbnails: [{url: "https://photo/dev.jpg"}]},
                                                    browseId: "UCdevid", channelId: "UCdevid"
                                                }}
                                            ]
                                        }
                                    }]
                                }
                            }
                        }
                    }]
                }
            }
        };

        var r1 = parseAccounts(data1);
        check(r1.active === "UCmainid", "qml_active_id");
        check(r1.accounts.length === 3, "qml_accounts_length_3");
        check(r1.accounts[0].id === "UCmainid", "qml_main_id");
        check(r1.accounts[0].name === "Krish G", "qml_main_name");
        check(r1.accounts[0].handle === "@krishg", "qml_main_handle");
        check(r1.accounts[0].photoUrl === "https://photo/main.jpg", "qml_main_photo");
        check(r1.accounts[0].active === true, "qml_main_active");
        check(r1.accounts[0].authUser === "0", "qml_main_auth_user");
        check(r1.accounts[1].id === "UCbrandid", "qml_brand1_id");
        check(r1.accounts[1].name === "Brand Music", "qml_brand1_name");
        check(r1.accounts[1].active === false, "qml_brand1_not_active");
        check(r1.accounts[1].authUser === "1", "qml_brand1_auth_user");
        check(r1.accounts[2].authUser === "2", "qml_brand2_auth_user");

        // ── 2. fallback to channelId when browseId missing ────────────
        var data2 = {
            contents: {
                twoColumnBrowseResultsRenderer: {
                    tabs: [{
                        tabRenderer: {
                            content: {
                                sectionListRenderer: {
                                    contents: [{
                                        itemSectionRenderer: {
                                            contents: [
                                                {activeAccountHeaderRenderer: {
                                                    accountName: {runs: [{text: "Krish G"}]},
                                                    channelId: "UCchannelonly"
                                                }},
                                                {switchAccountItemRenderer: {
                                                    title: {runs: [{text: "Brand"}]},
                                                    thumbnail: {thumbnails: []},
                                                    channelId: "UCbrandonly"
                                                }}
                                            ]
                                        }
                                    }]
                                }
                            }
                        }
                    }]
                }
            }
        };

        var r2 = parseAccounts(data2);
        check(r2.accounts.length === 2, "qml_fallback_length_2");
        check(r2.accounts[0].id === "UCchannelonly", "qml_fallback_channel_id");
        check(r2.accounts[1].id === "UCbrandonly", "qml_fallback_brand_id");
        check(r2.accounts[1].authUser === "1", "qml_fallback_auth_user");

        // ── 3. skip duplicate matching active account ─────────────────
        var data3 = {
            contents: {
                twoColumnBrowseResultsRenderer: {
                    tabs: [{
                        tabRenderer: {
                            content: {
                                sectionListRenderer: {
                                    contents: [{
                                        itemSectionRenderer: {
                                            contents: [
                                                {activeAccountHeaderRenderer: {
                                                    accountName: {runs: [{text: "Krish G"}]},
                                                    browseId: "UCmainid", channelId: "UCmainid"
                                                }},
                                                {switchAccountItemRenderer: {
                                                    browseId: "UCmainid", channelId: "UCmainid"
                                                }},
                                                {switchAccountItemRenderer: {
                                                    title: {runs: [{text: "Real Brand"}]},
                                                    browseId: "UCbrand", channelId: "UCbrand"
                                                }}
                                            ]
                                        }
                                    }]
                                }
                            }
                        }
                    }]
                }
            }
        };

        var r3 = parseAccounts(data3);
        check(r3.accounts.length === 2, "qml_skip_duplicate_length_2");
        check(r3.accounts[1].name === "Real Brand", "qml_skip_duplicate_name");

        // ── 4. empty brand list ───────────────────────────────────────
        var data4 = {
            contents: {
                twoColumnBrowseResultsRenderer: {
                    tabs: [{
                        tabRenderer: {
                            content: {
                                sectionListRenderer: {
                                    contents: [{
                                        itemSectionRenderer: {
                                            contents: [
                                                {activeAccountHeaderRenderer: {
                                                    accountName: {runs: [{text: "Krish G"}]},
                                                    browseId: "UCmainid", channelId: "UCmainid"
                                                }}
                                            ]
                                        }
                                    }]
                                }
                            }
                        }
                    }]
                }
            }
        };

        var r4 = parseAccounts(data4);
        check(r4.accounts.length === 1, "qml_empty_brands_length_1");
        check(r4.accounts[0].authUser === "0", "qml_empty_brands_auth_user");
        check(r4.accounts[0].active === true, "qml_empty_brands_active");

        // ── 5. throws when no active account header ───────────────────
        var threw = false;
        try { parseAccounts({contents: {}}); } catch (e) { threw = e.message === "web_session_unavailable"; }
        check(threw, "qml_throws_no_active");

        console.warn("DONE");
        exitTimer.start();
    }
    function check(ok, name) { console.warn((ok ? "PASS " : "FAIL ") + name); }
    Timer { id: exitTimer; interval: 100; repeat: false; onTriggered: Qt.exit(0) }
}
