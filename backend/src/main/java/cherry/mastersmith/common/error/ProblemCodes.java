/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cherry.mastersmith.common.error;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * アプリが返すすべての問題の種類（ERR-012 の 63 件）。
 *
 * <p>名前は仕様の表のとおり。説明とすべきことの文は表の「意味」を保って書く。
 */
public final class ProblemCodes {

    // 共通
    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    public static final String MALFORMED_REQUEST = "MALFORMED_REQUEST";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
    public static final String NOT_ACCEPTABLE = "NOT_ACCEPTABLE";
    public static final String PAYLOAD_TOO_LARGE = "PAYLOAD_TOO_LARGE";
    public static final String UNSUPPORTED_MEDIA_TYPE = "UNSUPPORTED_MEDIA_TYPE";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    // アクセス
    public static final String ACCESS_DENIED = "ACCESS_DENIED";
    public static final String REQUEST_REJECTED = "REQUEST_REJECTED";
    // 認証
    public static final String AUTHENTICATION_FAILED = "AUTHENTICATION_FAILED";
    public static final String AUTHENTICATION_REQUIRED = "AUTHENTICATION_REQUIRED";
    public static final String REFRESH_FAILED = "REFRESH_FAILED";
    public static final String ORIGIN_NOT_ALLOWED = "ORIGIN_NOT_ALLOWED";
    // 利用者
    public static final String PASSWORD_CURRENT_MISMATCH = "PASSWORD_CURRENT_MISMATCH";
    public static final String USER_NOT_FOUND = "USER_NOT_FOUND";
    // 利用者の管理
    public static final String USER_ADMIN_SELF_OPERATION = "USER_ADMIN_SELF_OPERATION";
    public static final String USER_ADMIN_TARGET_SUSPENDED = "USER_ADMIN_TARGET_SUSPENDED";
    public static final String USER_ADMIN_NO_CHANGE = "USER_ADMIN_NO_CHANGE";
    public static final String USER_ADMIN_LAST_ADMIN = "USER_ADMIN_LAST_ADMIN";
    public static final String USER_ADMIN_BUSY = "USER_ADMIN_BUSY";
    // 招待と登録
    public static final String INVITATION_EMAIL_REGISTERED = "INVITATION_EMAIL_REGISTERED";
    public static final String INVITATION_ALREADY_PENDING = "INVITATION_ALREADY_PENDING";
    public static final String INVITATION_NOT_CONFIGURED = "INVITATION_NOT_CONFIGURED";
    public static final String INVITATION_NOT_FOUND = "INVITATION_NOT_FOUND";
    public static final String REGISTRATION_LINK_INVALID = "REGISTRATION_LINK_INVALID";
    // グループ
    public static final String GROUP_NOT_FOUND = "GROUP_NOT_FOUND";
    public static final String GROUP_NAME_DUPLICATE = "GROUP_NAME_DUPLICATE";
    public static final String GROUP_IN_USE = "GROUP_IN_USE";
    public static final String GROUP_NO_CHANGE = "GROUP_NO_CHANGE";
    public static final String GROUP_BUSY = "GROUP_BUSY";
    // ロールと権限
    public static final String ROLE_NOT_FOUND = "ROLE_NOT_FOUND";
    public static final String ROLE_NAME_DUPLICATE = "ROLE_NAME_DUPLICATE";
    public static final String ROLE_IN_USE = "ROLE_IN_USE";
    public static final String ROLE_NO_CHANGE = "ROLE_NO_CHANGE";
    public static final String ROLE_BUSY = "ROLE_BUSY";
    public static final String PERMISSION_TARGET_NOT_IN_DSL = "PERMISSION_TARGET_NOT_IN_DSL";
    public static final String DSL_NOT_APPLIED = "DSL_NOT_APPLIED";
    public static final String ROLE_NOT_ASSIGNED = "ROLE_NOT_ASSIGNED";
    public static final String ROLE_TRANSFER_INVALID = "ROLE_TRANSFER_INVALID";
    public static final String ROLE_TRANSFER_STALE = "ROLE_TRANSFER_STALE";
    // DSL の管理
    public static final String DSL_INVALID = "DSL_INVALID";
    public static final String DSL_TOO_LARGE = "DSL_TOO_LARGE";
    public static final String DSL_PREVIEW_NOT_FOUND = "DSL_PREVIEW_NOT_FOUND";
    public static final String DSL_PREVIEW_CHANGED = "DSL_PREVIEW_CHANGED";
    public static final String DSL_APPLIED_NOT_FOUND = "DSL_APPLIED_NOT_FOUND";
    public static final String DSL_REVISION_NOT_FOUND = "DSL_REVISION_NOT_FOUND";
    public static final String TARGET_DB_UNCONFIGURED = "TARGET_DB_UNCONFIGURED";
    public static final String TARGET_DB_UNAVAILABLE = "TARGET_DB_UNAVAILABLE";
    public static final String DSL_BUSY = "DSL_BUSY";
    // 業務データ
    public static final String BUSINESS_DSL_NOT_APPLIED = "BUSINESS_DSL_NOT_APPLIED";
    public static final String BUSINESS_TABLE_NOT_FOUND = "BUSINESS_TABLE_NOT_FOUND";
    public static final String BUSINESS_ROW_NOT_FOUND = "BUSINESS_ROW_NOT_FOUND";
    public static final String BUSINESS_ROW_OPERATION_NOT_ALLOWED = "BUSINESS_ROW_OPERATION_NOT_ALLOWED";
    public static final String BUSINESS_ROW_NOT_UNIQUE = "BUSINESS_ROW_NOT_UNIQUE";
    public static final String BUSINESS_TARGET_DB_MISMATCH = "BUSINESS_TARGET_DB_MISMATCH";
    public static final String BUSINESS_TARGET_DB_UNAVAILABLE = "BUSINESS_TARGET_DB_UNAVAILABLE";
    public static final String BUSINESS_TARGET_DB_TIMEOUT = "BUSINESS_TARGET_DB_TIMEOUT";
    public static final String BUSINESS_DEFINITION_CHANGED = "BUSINESS_DEFINITION_CHANGED";
    public static final String BUSINESS_WRITE_NOT_CONFIGURED = "BUSINESS_WRITE_NOT_CONFIGURED";
    public static final String BUSINESS_DUPLICATE_VALUE = "BUSINESS_DUPLICATE_VALUE";
    public static final String BUSINESS_REFERENCE_NOT_FOUND = "BUSINESS_REFERENCE_NOT_FOUND";
    public static final String BUSINESS_SAVE_REJECTED = "BUSINESS_SAVE_REJECTED";

    private static final List<ProblemType> ALL;

    static {
        List<ProblemType> l = new ArrayList<>();
        // 共通
        l.add(p(
                VALIDATION_FAILED,
                400,
                "入力の検証に失敗しました",
                "Validation failed",
                "要求の入力値が決まりに合いません（必須の値が無い、形式や範囲が正しくないなど）。",
                "The input values of the request do not meet the rules (a required value is missing, or a format or range is invalid).",
                "入力の内容を見直して、もう一度送ってください。",
                "Review the input and send the request again."));
        l.add(p(
                MALFORMED_REQUEST,
                400,
                "要求の形式が正しくありません",
                "Malformed request",
                "要求の本文を読み取れません（JSON の形式が正しくないなど）。",
                "The request body cannot be read (for example, the JSON is malformed).",
                "要求の本文の形式を確かめてください。",
                "Check the format of the request body."));
        l.add(p(
                NOT_FOUND,
                404,
                "見つかりません",
                "Not found",
                "指定された API または情報がありません。",
                "The specified API or information does not exist.",
                "URL を確かめてください。",
                "Check the URL."));
        l.add(p(
                METHOD_NOT_ALLOWED,
                405,
                "許可されていない操作です",
                "Method not allowed",
                "その URL では要求の HTTP メソッドを使えません。",
                "The HTTP method of the request cannot be used for the URL.",
                "Allow ヘッダーに示されたメソッドを使ってください。",
                "Use one of the methods listed in the Allow header."));
        l.add(p(
                NOT_ACCEPTABLE,
                406,
                "応答の形式に対応していません",
                "Not acceptable",
                "Accept で求められた形式で応答を返せません。",
                "A response cannot be returned in the format requested by Accept.",
                "Accept の値を確かめてください。",
                "Check the Accept header."));
        l.add(p(
                PAYLOAD_TOO_LARGE,
                413,
                "要求が大きすぎます",
                "Payload too large",
                "要求の本文が大きさの上限を超えました。",
                "The request body exceeded the size limit.",
                "本文を小さくしてから送ってください。",
                "Make the request body smaller and send it again."));
        l.add(p(
                UNSUPPORTED_MEDIA_TYPE,
                415,
                "対応していない形式です",
                "Unsupported media type",
                "要求の本文の形式（Content-Type）に対応していません。",
                "The format of the request body (Content-Type) is not supported.",
                "対応している形式で送ってください。",
                "Send the request in a supported format."));
        l.add(p(
                INTERNAL_ERROR,
                500,
                "サーバーでエラーが起きました",
                "Internal server error",
                "サーバーで想定していないエラーが起きました。",
                "An unexpected error occurred on the server.",
                "しばらくしてからもう一度試してください。続くときは、トレースID を添えて管理者に連絡してください。",
                "Try again later. If the problem continues, contact the administrator with the trace ID."));
        // アクセス
        l.add(p(
                ACCESS_DENIED,
                403,
                "この操作を行う権限がありません",
                "Access denied",
                "ログイン中の利用者には、その操作を行う権限がありません。",
                "The signed-in user does not have permission for the operation.",
                "権限が必要なときは管理者に相談してください。",
                "Ask the administrator if you need the permission."));
        l.add(p(
                REQUEST_REJECTED,
                400,
                "要求を受け付けられません",
                "Request rejected",
                "要求の URL に、安全のために受け付けない書き方が含まれています。",
                "The request URL contains a form that is not accepted for security reasons.",
                "URL を確かめてください。",
                "Check the URL."));
        // 認証
        l.add(p(
                AUTHENTICATION_FAILED,
                401,
                "ログインできませんでした",
                "Authentication failed",
                "ログインの照合に失敗しました（メールアドレスかパスワードが正しくない、など）。",
                "Sign-in failed (for example, the email address or password is incorrect).",
                "メールアドレスとパスワードを確かめてください。",
                "Check your email address and password."));
        l.add(p(
                AUTHENTICATION_REQUIRED,
                401,
                "ログインが必要です",
                "Authentication required",
                "ログインが要る API に、有効なアクセストークンがありません。",
                "The API requires sign-in, but no valid access token was provided.",
                "ログインしてください。",
                "Sign in."));
        l.add(p(
                REFRESH_FAILED,
                401,
                "ログインの状態を更新できませんでした",
                "Session refresh failed",
                "リフレッシュトークンが無いか、無効か、期限切れです。",
                "The refresh token is missing, invalid, or expired.",
                "もう一度ログインしてください。",
                "Sign in again."));
        l.add(p(
                ORIGIN_NOT_ALLOWED,
                403,
                "許可されていない送り元です",
                "Origin not allowed",
                "要求の送り元（Origin）が配信元と一致しません。",
                "The origin of the request does not match the origin of the application.",
                "アプリの画面から操作してください。",
                "Operate from the application's screens."));
        // 利用者
        l.add(p(
                PASSWORD_CURRENT_MISMATCH,
                400,
                "今のパスワードが正しくありません",
                "Current password is incorrect",
                "パスワードの変更で、入力した今のパスワードが正しくありません。",
                "The current password entered for the password change is incorrect.",
                "今のパスワードを確かめてください。",
                "Check your current password."));
        l.add(p(
                USER_NOT_FOUND,
                404,
                "利用者が見つかりません",
                "User not found",
                "指定した利用者がいません。",
                "The specified user does not exist.",
                null,
                null));
        // 利用者の管理
        l.add(p(
                USER_ADMIN_SELF_OPERATION,
                409,
                "自分自身には行えない操作です",
                "This operation cannot be applied to yourself",
                "自分自身の管理者の印・利用の停止は変えられません。",
                "You cannot change your own administrator flag or suspension.",
                "ほかの管理者に依頼してください。",
                "Ask another administrator."));
        l.add(p(
                USER_ADMIN_TARGET_SUSPENDED,
                409,
                "対象の利用者は停止中です",
                "The user is suspended",
                "停止中の利用者の管理者の印は変えられません。",
                "The administrator flag of a suspended user cannot be changed.",
                "先に停止を解いてください。",
                "Resume the user first."));
        l.add(p(
                USER_ADMIN_NO_CHANGE,
                409,
                "変えるものがありません",
                "Nothing to change",
                "利用者はすでにその状態です。",
                "The user is already in that state.",
                "画面を読み直して、今の状態を確かめてください。",
                "Reload the screen and check the current state."));
        l.add(p(
                USER_ADMIN_LAST_ADMIN,
                409,
                "最後の有効な管理者です",
                "This is the last active administrator",
                "有効な管理者が 0 人になる操作は行えません。",
                "The operation would leave no active administrator.",
                "先にほかの利用者を管理者にしてください。",
                "Make another user an administrator first."));
        l.add(p(
                USER_ADMIN_BUSY,
                409,
                "ほかの操作と重なりました",
                "Another operation is in progress",
                "同じ利用者へのほかの操作を待てませんでした（状態は変わっていません）。",
                "Another operation on the same user could not be waited for (nothing was changed).",
                "しばらくしてからもう一度試してください。",
                "Try again later."));
        // 招待と登録
        l.add(p(
                INVITATION_EMAIL_REGISTERED,
                409,
                "登録済みのメールアドレスです",
                "Email address already registered",
                "そのメールアドレスの利用者がすでにいます。",
                "A user with the email address already exists.",
                null,
                null));
        l.add(p(
                INVITATION_ALREADY_PENDING,
                409,
                "招待中のメールアドレスです",
                "Invitation already pending",
                "そのメールアドレスへの有効な招待がすでにあります。",
                "A valid invitation to the email address already exists.",
                "招待の一覧で、今の招待を送り直すか取り消してください。",
                "Resend or cancel the existing invitation from the invitation list."));
        l.add(p(
                INVITATION_NOT_CONFIGURED,
                503,
                "招待を使えない設定です",
                "Invitations are not configured",
                "招待のリンクのベースURL か、メールの送信の設定がありません。",
                "The base URL for invitation links or the mail settings are missing.",
                "運用の担当者に設定を依頼してください。",
                "Ask the operator to configure the settings."));
        l.add(p(
                INVITATION_NOT_FOUND,
                404,
                "招待が見つかりません",
                "Invitation not found",
                "指定した招待が無いか、完了または取り消し済みです。",
                "The specified invitation does not exist, or it has been completed or cancelled.",
                "招待の一覧を読み直してください。",
                "Reload the invitation list."));
        l.add(p(
                REGISTRATION_LINK_INVALID,
                404,
                "このリンクは使えません",
                "This link cannot be used",
                "招待のリンクが無効か、期限切れか、使用済みです。",
                "The invitation link is invalid, expired, or already used.",
                "管理者に招待の送り直しを依頼してください。",
                "Ask the administrator to resend the invitation."));
        // グループ
        l.add(p(
                GROUP_NOT_FOUND,
                404,
                "グループが見つかりません",
                "Group not found",
                "指定したグループがありません。",
                "The specified group does not exist.",
                null,
                null));
        l.add(p(
                GROUP_NAME_DUPLICATE,
                409,
                "同じ名前のグループがあります",
                "A group with the same name exists",
                "同じ名前（大文字と小文字の違いを除く）のグループがあります。",
                "A group with the same name (ignoring case) exists.",
                "別の名前にしてください。",
                "Use a different name."));
        l.add(p(
                GROUP_IN_USE,
                409,
                "グループは使用中です",
                "The group is in use",
                "メンバーかロールの割り当てが残っているため、削除できません。",
                "The group cannot be deleted because members or role assignments remain.",
                "先にメンバーとロールの割り当てを外してください。",
                "Remove the members and role assignments first."));
        l.add(p(
                GROUP_NO_CHANGE,
                409,
                "変えるものがありません",
                "Nothing to change",
                "グループはすでにその状態です。",
                "The group is already in that state.",
                null,
                null));
        l.add(p(
                GROUP_BUSY,
                409,
                "ほかの操作と重なりました",
                "Another operation is in progress",
                "同じグループへのほかの操作を待てませんでした（状態は変わっていません）。",
                "Another operation on the same group could not be waited for (nothing was changed).",
                "しばらくしてからもう一度試してください。",
                "Try again later."));
        // ロールと権限
        l.add(p(
                ROLE_NOT_FOUND,
                404,
                "ロールが見つかりません",
                "Role not found",
                "指定したロールがありません。",
                "The specified role does not exist.",
                null,
                null));
        l.add(p(
                ROLE_NAME_DUPLICATE,
                409,
                "同じ名前のロールがあります",
                "A role with the same name exists",
                "同じ名前（大文字と小文字の違いを除く）のロールがあります。",
                "A role with the same name (ignoring case) exists.",
                "別の名前にしてください。",
                "Use a different name."));
        l.add(p(
                ROLE_IN_USE,
                409,
                "ロールは使用中です",
                "The role is in use",
                "利用者かグループへの割り当てが残っているため、削除できません。",
                "The role cannot be deleted because assignments to users or groups remain.",
                "先に割り当てを外してください。",
                "Remove the assignments first."));
        l.add(p(
                ROLE_NO_CHANGE,
                409,
                "変えるものがありません",
                "Nothing to change",
                "ロールはすでにその状態です。",
                "The role is already in that state.",
                null,
                null));
        l.add(p(
                ROLE_BUSY,
                409,
                "ほかの操作と重なりました",
                "Another operation is in progress",
                "同じロールへのほかの操作を待てませんでした（状態は変わっていません）。",
                "Another operation on the same role could not be waited for (nothing was changed).",
                "しばらくしてからもう一度試してください。",
                "Try again later."));
        l.add(p(
                PERMISSION_TARGET_NOT_IN_DSL,
                409,
                "今の DSL に無い対象です",
                "The target is not in the current DSL",
                "今の DSL に無い対象には権限を設定できません。",
                "Permissions cannot be set for a target that is not in the current DSL.",
                "画面を読み直してください。",
                "Reload the screen."));
        l.add(p(
                DSL_NOT_APPLIED,
                409,
                "DSL が適用されていません",
                "No DSL is applied",
                "適用済みの DSL が無く、権限を設定する対象がありません。",
                "No DSL is applied, so there is no target to set permissions for.",
                "先に DSL を適用してください。",
                "Apply a DSL first."));
        l.add(p(
                ROLE_NOT_ASSIGNED,
                409,
                "割り当てられていないロールです",
                "The role is not assigned",
                "作業ロールに、自分に割り当てられていないロールを選びました。",
                "A role that is not assigned to you was selected as the work role.",
                "画面を読み直して、割り当てられたロールから選んでください。",
                "Reload the screen and choose one of your assigned roles."));
        l.add(p(
                ROLE_TRANSFER_INVALID,
                400,
                "権限の YAML に誤りがあります",
                "The permission YAML has errors",
                "権限の YAML を読めないか、中身に誤りがあります。",
                "The permission YAML cannot be read or contains errors.",
                "誤りの一覧を見て YAML を直してください。",
                "Fix the YAML according to the list of errors."));
        l.add(p(
                ROLE_TRANSFER_STALE,
                409,
                "確かめの後に状態が変わりました",
                "The state changed after the check",
                "確かめの後に、ロール・権限の設定・DSL が変わりました。",
                "Roles, permission settings, or the DSL changed after the check.",
                "もう一度確かめてから適用してください。",
                "Check again and then apply."));
        // DSL の管理
        l.add(p(
                DSL_INVALID,
                422,
                "DSL が検証を通りません",
                "Invalid DSL",
                "DSL の書式・版・内容が決まりに合いません。",
                "The format, version, or content of the DSL does not meet the rules.",
                "誤りの一覧を見て DSL を直してください。",
                "Fix the DSL according to the list of errors."));
        l.add(p(
                DSL_TOO_LARGE,
                413,
                "DSL が大きすぎます",
                "DSL too large",
                "投入した DSL の本文が大きさの上限を超えました。",
                "The submitted DSL exceeded the size limit.",
                null,
                null));
        l.add(p(
                DSL_PREVIEW_NOT_FOUND,
                404,
                "プレビューがありません",
                "No preview",
                "プレビュー中の DSL がありません。",
                "There is no DSL in preview.",
                null,
                null));
        l.add(p(
                DSL_PREVIEW_CHANGED,
                409,
                "プレビューが変わりました",
                "Preview changed",
                "適用しようとしたプレビューが置き換えられたか、破棄されました。",
                "The preview to be applied has been replaced or discarded.",
                "プレビューを読み直して確かめてください。",
                "Reload the preview and check it."));
        l.add(p(
                DSL_APPLIED_NOT_FOUND,
                404,
                "適用中の DSL がありません",
                "No applied DSL",
                "適用中の DSL がまだありません。",
                "No DSL has been applied yet.",
                null,
                null));
        l.add(p(
                DSL_REVISION_NOT_FOUND,
                404,
                "履歴の版がありません",
                "Revision not found",
                "指定した版が履歴にありません（件数の上限で消えた場合を含みます）。",
                "The specified revision is not in the history (including revisions removed by the limit).",
                null,
                null));
        l.add(p(
                TARGET_DB_UNCONFIGURED,
                503,
                "対象DB が設定されていません",
                "Target database not configured",
                "対象DB の接続先が設定されていないため、スキーマを読み込めません。",
                "The schema cannot be loaded because the target database connection is not configured.",
                "運用の担当者に設定を依頼してください。",
                "Ask the operator to configure the connection."));
        l.add(p(
                TARGET_DB_UNAVAILABLE,
                503,
                "対象DB に接続できません",
                "Target database unavailable",
                "対象DB に接続できないか時間内に応答が無く、スキーマを読み込めません。",
                "The schema cannot be loaded because the target database is unreachable or did not respond in time.",
                "しばらくしてからもう一度試してください。",
                "Try again later."));
        l.add(p(
                DSL_BUSY,
                503,
                "ほかの処理中です",
                "Busy",
                "DSL のほかの重い処理が進んでいるため、受け付けられません（状態は変わっていません）。",
                "Another heavy DSL operation is in progress, so the request was not accepted (nothing was changed).",
                "しばらくしてからもう一度試してください。",
                "Try again later."));
        // 業務データ
        l.add(p(
                BUSINESS_DSL_NOT_APPLIED,
                404,
                "DSL が適用されていません",
                "No DSL is applied",
                "業務データの定義（DSL）がまだ適用されていません。",
                "The business data definition (DSL) has not been applied yet.",
                null,
                null));
        l.add(p(
                BUSINESS_TABLE_NOT_FOUND,
                404,
                "テーブルが見つかりません",
                "Table not found",
                "指定したテーブルが適用中の DSL にありません。",
                "The specified table is not in the applied DSL.",
                null,
                null));
        l.add(p(
                BUSINESS_ROW_NOT_FOUND,
                404,
                "行が見つかりません",
                "Row not found",
                "指定した行がありません。",
                "The specified row does not exist.",
                null,
                null));
        l.add(p(
                BUSINESS_ROW_OPERATION_NOT_ALLOWED,
                409,
                "このテーブルではその操作を行えません",
                "The operation is not allowed for this table",
                "主キーが無い・主キーを見られない・ビューであるなどで、行を1件に決める操作ができません。",
                "The operation that identifies a single row cannot be performed (no primary key, the primary key is not visible, or the table is a view).",
                null,
                null));
        l.add(p(
                BUSINESS_ROW_NOT_UNIQUE,
                409,
                "行が1つに決まりません",
                "The row is not unique",
                "指定した主キーに当たる行が2行以上あります。",
                "Two or more rows match the specified primary key.",
                null,
                null));
        l.add(p(
                BUSINESS_TARGET_DB_MISMATCH,
                409,
                "DSL と対象DB が合いません",
                "The DSL does not match the target database",
                "DSL のテーブル・カラムが対象DB に無いか、値を DSL の型で読めません。",
                "A table or column of the DSL is not in the target database, or a value cannot be read with the DSL type.",
                "管理者に DSL の見直しを依頼してください。",
                "Ask the administrator to review the DSL."));
        l.add(p(
                BUSINESS_TARGET_DB_UNAVAILABLE,
                503,
                "対象DB に接続できません",
                "The target database is unavailable",
                "対象DB に接続できないか、接続が設定されていません。",
                "The target database cannot be reached, or the connection is not configured.",
                "しばらくしてからもう一度試してください。",
                "Try again later."));
        l.add(p(
                BUSINESS_TARGET_DB_TIMEOUT,
                503,
                "対象DB の問い合わせが時間切れになりました",
                "The target database query timed out",
                "対象DB の問い合わせが時間の上限までに終わりませんでした。",
                "The target database query did not finish within the time limit.",
                "条件を絞るか、しばらくしてからもう一度試してください。",
                "Narrow the conditions or try again later."));
        l.add(p(
                BUSINESS_DEFINITION_CHANGED,
                409,
                "テーブルの定義が変わりました",
                "The table definition has changed",
                "画面を開いた後にテーブルの定義（DSL または作業ロール）が変わったため、保存しませんでした。",
                "The table definition (DSL or work role) changed after the screen was opened, so nothing was saved.",
                "画面を読み直してから、もう一度操作してください。",
                "Reload the screen and try again."));
        l.add(p(
                BUSINESS_WRITE_NOT_CONFIGURED,
                409,
                "業務データの書き込みが設定されていません",
                "Writing business data is not configured",
                "対象DB の書き込みの接続が設定されていません。",
                "The write connection to the target database is not configured.",
                "運用の担当者に設定を依頼してください。",
                "Ask the operator to configure the connection."));
        l.add(p(
                BUSINESS_DUPLICATE_VALUE,
                409,
                "同じ値の行があります",
                "A row with the same value exists",
                "重ならないように決めた項目に、ほかの行と同じ値が入っています。",
                "A field that must be unique has the same value as another row.",
                "値を変えてください。",
                "Change the value."));
        l.add(p(
                BUSINESS_REFERENCE_NOT_FOUND,
                409,
                "参照先に無い値です",
                "The referenced value does not exist",
                "参照する項目に、参照先に無い値が入っています。",
                "A referencing field has a value that does not exist in the referenced table.",
                "参照先にある値を選んでください。",
                "Choose a value that exists in the referenced table."));
        l.add(p(
                BUSINESS_SAVE_REJECTED,
                409,
                "対象DB が保存を受け付けませんでした",
                "The target database rejected the save",
                "対象DB の決まり（参照されている行・必須・長さ・桁など）に合いませんでした。",
                "The data did not meet the rules of the target database (referenced rows, required values, length, digits, and so on).",
                "入力の内容を見直してください。",
                "Review the input."));
        ALL = Collections.unmodifiableList(l);
    }

    private ProblemCodes() {}

    /** すべての問題の種類（定義の順）。 */
    public static List<ProblemType> all() {
        return ALL;
    }

    private static ProblemType p(
            String code,
            int status,
            String titleJa,
            String titleEn,
            String descJa,
            String descEn,
            String resJa,
            String resEn) {
        return new ProblemType(
                code,
                status,
                LocalizedText.of(titleJa, titleEn),
                LocalizedText.of(descJa, descEn),
                resJa == null ? null : LocalizedText.of(resJa, resEn));
    }
}
