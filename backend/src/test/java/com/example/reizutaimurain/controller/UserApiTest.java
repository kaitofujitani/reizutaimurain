package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.reizutaimurain.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * A15 プロフィール・A16 ユーザーの投稿・A19 フォロー・A20 解除・A21/A22 フォロー中・フォロワーの一覧 を、
 * 本物の PostgreSQL（Testcontainers）で確かめる。要件定義書「12. 受け入れ基準」の T15・T16・T17 のサーバー側と、
 * docs/features/f7-profile.md・f8-follow.md のルール
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class UserApiTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    /** フォローする人（A）とされる人（B） */
    Browser a;
    String aName;
    Browser b;
    String bName;

    @BeforeEach
    void setUp() throws Exception {
        aName = newUsername();
        a = signup(aName);
        bName = newUsername();
        b = signup(bName);
    }

    static String newUsername() {
        return "prof_" + SEQ.incrementAndGet();
    }

    Browser signup(String username) throws Exception {
        Browser browser = new Browser(mockMvc);
        browser.get("/api/me");
        MvcResult result = browser.post("/api/auth/signup", """
                {"username": "%s", "displayName": "表示名 %s", "email": "%s@example.com", "password": "password123"}
                """.formatted(username, username, username));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return browser;
    }

    static Object json(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    static List<String> usernames(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].username");
    }

    long postOk(Browser browser, String body) throws Exception {
        MvcResult result = browser.postMultipart("/api/posts", Map.of("body", body));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return ((Number) json(result, "$.id")).longValue();
    }

    @Nested
    class プロフィール {

        @Test
        void ほかの人のプロフィールを返す_大文字でも見つかる() throws Exception {
            MvcResult result = a.get("/api/users/" + bName.toUpperCase());

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.username")).isEqualTo(bName);
            assertThat(json(result, "$.displayName")).isEqualTo("表示名 " + bName);
            assertThat(json(result, "$.avatarUrl")).isNull();
            assertThat(json(result, "$.bio")).isNull();
            assertThat(json(result, "$.followedByMe")).isEqualTo(false);
            assertThat(json(result, "$.me")).isEqualTo(false);
            assertThat(json(result, "$.followingCount")).isEqualTo(0);
            assertThat(json(result, "$.followerCount")).isEqualTo(0);
        }

        @Test
        void T17_自分のプロフィールはmeがtrue() throws Exception {
            assertThat(json(a.get("/api/users/" + aName), "$.me")).isEqualTo(true);
        }

        @Test
        void いなければ404で_このユーザーは見つかりませんでした() throws Exception {
            MvcResult result = a.get("/api/users/nobody_here");

            assertThat(result.getResponse().getStatus()).isEqualTo(404);
            assertThat(json(result, "$.error")).isEqualTo("このユーザーは見つかりませんでした");
            assertThat(a.get("/api/users/nobody_here/posts").getResponse().getStatus()).isEqualTo(404);
            assertThat(a.get("/api/users/nobody_here/following").getResponse().getStatus()).isEqualTo(404);
        }

        @Test
        void ユーザーの投稿を新しい順に20件ずつ返し_ほかの人の投稿は入らない() throws Exception {
            List<Long> posted = new ArrayList<>();
            for (int i = 1; i <= 21; i++) {
                posted.add(postOk(b, "B の投稿 " + i));
            }
            postOk(a, "A の投稿");

            MvcResult page1 = a.get("/api/users/" + bName + "/posts");
            List<Number> ids1 = JsonPath.read(page1.getResponse().getContentAsString(), "$.items[*].id");
            assertThat(ids1.stream().map(Number::longValue).toList()).containsExactlyElementsOf(posted.reversed().subList(0, 20));

            MvcResult page2 = a.get("/api/users/" + bName + "/posts?cursor=" + json(page1, "$.nextCursor"));
            List<Number> ids2 = JsonPath.read(page2.getResponse().getContentAsString(), "$.items[*].id");
            assertThat(ids2.stream().map(Number::longValue).toList()).containsExactly(posted.getFirst());
            assertThat(json(page2, "$.nextCursor")).isNull();
        }

        @Test
        void ログインしていなければ401() throws Exception {
            assertThat(new Browser(mockMvc).get("/api/users/" + bName).getResponse().getStatus()).isEqualTo(401);
        }
    }

    @Nested
    class フォロー {

        @Test
        void T15_フォローするとBのフォロワー数とAのフォロー数が1増え_フォロー中タブにBの投稿が出る() throws Exception {
            long bPost = postOk(b, "B の投稿");

            MvcResult result = a.put("/api/users/" + bName + "/follow");

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.followedByMe")).isEqualTo(true);
            assertThat(json(result, "$.followerCount")).isEqualTo(1);
            assertThat(json(a.get("/api/users/" + bName), "$.followedByMe")).isEqualTo(true);
            assertThat(json(a.get("/api/users/" + aName), "$.followingCount")).isEqualTo(1);
            assertThat(JsonPath.<List<Number>>read(a.get("/api/posts?tab=following").getResponse().getContentAsString(), "$.items[*].id"))
                    .extracting(Number::longValue).contains(bPost);
        }

        @Test
        void T16_解除すると件数が1減り_フォロー中タブにBの投稿が出なくなる() throws Exception {
            long bPost = postOk(b, "B の投稿");
            a.put("/api/users/" + bName + "/follow");

            MvcResult result = a.delete("/api/users/" + bName + "/follow");

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.followedByMe")).isEqualTo(false);
            assertThat(json(result, "$.followerCount")).isEqualTo(0);
            assertThat(json(a.get("/api/users/" + aName), "$.followingCount")).isEqualTo(0);
            assertThat(JsonPath.<List<Number>>read(a.get("/api/posts?tab=following").getResponse().getContentAsString(), "$.items[*].id"))
                    .extracting(Number::longValue).doesNotContain(bPost);
        }

        @Test
        void 何度フォローしても1回分で_フォローしていないのに解除してもエラーにしない() throws Exception {
            a.put("/api/users/" + bName + "/follow");
            MvcResult again = a.put("/api/users/" + bName + "/follow");
            assertThat(again.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(again, "$.followerCount")).isEqualTo(1);

            a.delete("/api/users/" + bName + "/follow");
            MvcResult againDelete = a.delete("/api/users/" + bName + "/follow");
            assertThat(againDelete.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(againDelete, "$.followerCount")).isEqualTo(0);
        }

        @Test
        void 自分自身は400_いないユーザーは404() throws Exception {
            MvcResult self = a.put("/api/users/" + aName + "/follow");
            assertThat(self.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(self, "$.error")).isEqualTo("自分自身はフォローできません");

            MvcResult missing = a.put("/api/users/nobody_here/follow");
            assertThat(missing.getResponse().getStatus()).isEqualTo(404);
            assertThat(json(missing, "$.error")).isEqualTo("このユーザーは見つかりませんでした");
        }

        @Test
        void CSRF対策のトークンがなければ403() throws Exception {
            a.put("/api/users/" + bName + "/follow");
            assertThat(a.deleteWithoutCsrf("/api/users/" + bName + "/follow").getResponse().getStatus()).isEqualTo(403);
            assertThat(json(a.get("/api/users/" + bName), "$.followedByMe")).isEqualTo(true);
        }
    }

    @Nested
    class 一覧 {

        @Test
        void フォロー中とフォロワーを新しくフォローした順に返し_自分の行はmeがtrue() throws Exception {
            String cName = newUsername();
            Browser c = signup(cName);
            a.put("/api/users/" + bName + "/follow");
            a.put("/api/users/" + cName + "/follow");
            c.put("/api/users/" + bName + "/follow");

            MvcResult following = b.get("/api/users/" + aName + "/following");
            assertThat(usernames(following)).containsExactly(cName, bName);
            // B から見ると、C はフォローしていない・自分の行は me
            assertThat(JsonPath.<List<Boolean>>read(following.getResponse().getContentAsString(), "$.items[*].followedByMe"))
                    .containsExactly(false, false);
            assertThat(JsonPath.<List<Boolean>>read(following.getResponse().getContentAsString(), "$.items[*].me"))
                    .containsExactly(false, true);

            MvcResult followers = a.get("/api/users/" + bName + "/followers");
            assertThat(usernames(followers)).containsExactly(cName, aName);
            assertThat(json(followers, "$.nextCursor")).isNull();
        }

        @Test
        void 二十件ずつ返し_nextCursorで続きを読める() throws Exception {
            List<String> followers = new ArrayList<>();
            for (int i = 0; i < 21; i++) {
                String name = newUsername();
                signup(name).put("/api/users/" + bName + "/follow");
                followers.add(name);
            }

            MvcResult page1 = a.get("/api/users/" + bName + "/followers");
            assertThat(usernames(page1)).containsExactlyElementsOf(followers.reversed().subList(0, 20));
            MvcResult page2 = a.get("/api/users/" + bName + "/followers?cursor=" + json(page1, "$.nextCursor"));
            assertThat(usernames(page2)).containsExactly(followers.getFirst());
            assertThat(json(page2, "$.nextCursor")).isNull();
        }
    }

    /** A23（docs/features/f9-user-search.md「4. 検索のルール」、要件定義書の T14） */
    @Nested
    class ユーザー検索 {

        /** ほかのテストのユーザーと重ならないキーワード */
        String key;

        @BeforeEach
        void setKey() {
            key = "kw" + SEQ.incrementAndGet() + "q";
        }

        @Test
        void T14_ユーザー名の一部で探せる_大文字小文字と先頭の_at_は区別せず_完全一致が先頭で残りはユーザー名の順() throws Exception {
            signup("zz_" + key);
            signup("A_" + key + "x");
            signup(key);
            signup("m" + key);
            a.put("/api/users/m" + key + "/follow");

            MvcResult result = a.get("/api/users?q=" + "@" + key.toUpperCase());

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(usernames(result)).containsExactly(key, "A_" + key + "x", "m" + key, "zz_" + key);
            assertThat(json(result, "$.items[2].followedByMe")).isEqualTo(true);
            assertThat(json(result, "$.items[0].followedByMe")).isEqualTo(false);
            assertThat(json(result, "$.nextPage")).isNull();
        }

        @Test
        void 自分も結果に出て_me_が_true() throws Exception {
            MvcResult result = a.get("/api/users?q=" + aName);

            assertThat(usernames(result)).containsExactly(aName);
            assertThat(json(result, "$.items[0].me")).isEqualTo(true);
        }

        @Test
        void 表示名では探さない() throws Exception {
            MvcResult result = a.get("/api/users?q=" + "表示名");

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(usernames(result)).isEmpty();
        }

        @Test
        void パーセントとアンダースコアはただの文字として探す() throws Exception {
            signup("x_" + key);
            signup("xa" + key);

            assertThat(usernames(a.get("/api/users?q=x_" + key))).containsExactly("x_" + key);
            assertThat(usernames(a.get("/api/users?q=%"))).isEmpty();
        }

        @Test
        void 二十件ずつ返し_続きは_page_で読む() throws Exception {
            List<String> names = new ArrayList<>();
            for (int i = 10; i < 31; i++) {
                names.add(key + i);
                signup(key + i);
            }

            MvcResult page1 = a.get("/api/users?q=" + key);
            assertThat(usernames(page1)).containsExactlyElementsOf(names.subList(0, 20));
            assertThat(json(page1, "$.nextPage")).isEqualTo(2);

            MvcResult page2 = a.get("/api/users?q=" + key + "&page=2");
            assertThat(usernames(page2)).containsExactly(names.get(20));
            assertThat(json(page2, "$.nextPage")).isNull();
        }

        @Test
        void キーワードが空_at_だけ_16文字なら400() throws Exception {
            for (String q : List.of("", "  ", "@", "a".repeat(16))) {
                MvcResult result = a.get("/api/users?q=" + q);
                assertThat(result.getResponse().getStatus()).as(q).isEqualTo(400);
                assertThat(json(result, "$.error")).isEqualTo("@ を除いて1〜15文字で入力してください");
            }
            assertThat(a.get("/api/users").getResponse().getStatus()).isEqualTo(400);
            // @ を除いて15文字なら探せる
            assertThat(a.get("/api/users?q=@" + "a".repeat(15)).getResponse().getStatus()).isEqualTo(200);
        }

        @Test
        void page_が1未満や数字でなければ400() throws Exception {
            assertThat(a.get("/api/users?q=a&page=0").getResponse().getStatus()).isEqualTo(400);
            assertThat(a.get("/api/users?q=a&page=x").getResponse().getStatus()).isEqualTo(400);
        }

        @Test
        void ログインしていなければ401() throws Exception {
            Browser guest = new Browser(mockMvc);
            assertThat(guest.get("/api/users?q=a").getResponse().getStatus()).isEqualTo(401);
        }
    }

    /** A17（docs/features/f7-profile.md「3.2」「4. 入力のルール」、要件定義書の T18 のうち表示名・自己紹介） */
    @Nested
    class プロフィールの編集 {

        @Test
        void T18_表示名と自己紹介を変えると_プロフィールと過去の投稿の表示に反映される() throws Exception {
            long postId = postOk(a, "変える前の投稿");

            MvcResult result = a.patch("/api/me/profile", """
                    {"displayName": "新しい名前", "bio": "1行目\\n2行目"}
                    """);

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.username")).isEqualTo(aName);
            assertThat(json(result, "$.displayName")).isEqualTo("新しい名前");
            assertThat(json(result, "$.bio")).isEqualTo("1行目\n2行目");

            MvcResult profile = b.get("/api/users/" + aName);
            assertThat(json(profile, "$.displayName")).isEqualTo("新しい名前");
            assertThat(json(profile, "$.bio")).isEqualTo("1行目\n2行目");
            assertThat(json(a.get("/api/me"), "$.displayName")).isEqualTo("新しい名前");
            assertThat(json(b.get("/api/posts/" + postId), "$.author.displayName")).isEqualTo("新しい名前");
        }

        @Test
        void 送った項目だけ変わる() throws Exception {
            a.patch("/api/me/profile", """
                    {"bio": "自己紹介"}
                    """);

            MvcResult result = a.patch("/api/me/profile", """
                    {"displayName": "名前だけ変える"}
                    """);

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.displayName")).isEqualTo("名前だけ変える");
            assertThat(json(result, "$.bio")).isEqualTo("自己紹介");
        }

        @Test
        void 前後の空白は除いて保存し_自己紹介を空にすると書いていない状態に戻る() throws Exception {
            a.patch("/api/me/profile", """
                    {"bio": "自己紹介"}
                    """);

            MvcResult result = a.patch("/api/me/profile", """
                    {"displayName": "  前後に空白  ", "bio": " \\r\\n "}
                    """);

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.displayName")).isEqualTo("前後に空白");
            assertThat(json(result, "$.bio")).isNull();
        }

        @Test
        void 見た目の1文字で数える_表示名50文字と自己紹介160文字は保存できる() throws Exception {
            String name = "👨‍👩‍👧".repeat(50);
            String bio = "あ".repeat(159) + "👍🏽";

            MvcResult result = a.patch("/api/me/profile", """
                    {"displayName": "%s", "bio": "%s"}
                    """.formatted(name, bio));

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.displayName")).isEqualTo(name);
            assertThat(json(result, "$.bio")).isEqualTo(bio);
        }

        @Test
        void 表示名が空白だけ_自己紹介が161文字なら400で_欄ごとの理由を返し_保存しない() throws Exception {
            MvcResult result = a.patch("/api/me/profile", """
                    {"displayName": "   ", "bio": "%s"}
                    """.formatted("あ".repeat(161)));

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.fields.displayName")).isEqualTo("1〜50文字で入力してください");
            assertThat(json(result, "$.fields.bio")).isEqualTo("160文字までで入力してください");
            MvcResult me = a.get("/api/me");
            assertThat(json(me, "$.displayName")).isEqualTo("表示名 " + aName);
            assertThat(json(me, "$.bio")).isNull();
        }

        @Test
        void 表示名が51文字なら400() throws Exception {
            MvcResult result = a.patch("/api/me/profile", """
                    {"displayName": "%s"}
                    """.formatted("あ".repeat(51)));

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.fields.displayName")).isEqualTo("1〜50文字で入力してください");
        }

        @Test
        void ログインしていなければ401() throws Exception {
            Browser guest = new Browser(mockMvc);
            guest.get("/api/me");

            MvcResult result = guest.patch("/api/me/profile", """
                    {"displayName": "名前"}
                    """);

            assertThat(result.getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        void CSRF対策のトークンがなければ403で_変わらない() throws Exception {
            MvcResult result = a.patchWithoutCsrf("/api/me/profile", """
                    {"displayName": "名前"}
                    """);

            assertThat(result.getResponse().getStatus()).isEqualTo(403);
            assertThat(json(a.get("/api/me"), "$.displayName")).isEqualTo("表示名 " + aName);
        }
    }
}
