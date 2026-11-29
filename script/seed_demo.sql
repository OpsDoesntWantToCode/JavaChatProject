-- Java Chat System -- Development & Demo Seed Data (PostgreSQL 16+)
-- Khởi tạo dữ liệu mẫu trên database MỚI đã chạy xong script/database.sql.
-- Cách chạy:
--   psql -X -w -v ON_ERROR_STOP=1 -U postgres -d java_chat_db -f script/seed_demo.sql
--
-- Tài khoản demo local (chỉ dùng cho môi trường dev/test; mật khẩu lưu dạng BCrypt $2a$10$ thật):
--   - Quản trị viên (ADMIN): hai.admin / Admin@123
--   - Người dùng mẫu (USER):  minh.dev, lan.nguyen, an.tran, binh.le, chau.pham, linh.ho, phuc.bui, ... / User@123
--   - Tài khoản bị khóa (LOCKED): ngoc.vo / User@123
--   - Tài khoản đã xóa mềm (DELETED): dung.do / User@123
-- Lưu ý: Tuyệt đối KHÔNG gộp nội dung file này vào script/database.sql.

BEGIN;
SET LOCAL search_path = public, pg_catalog;

DO $$
DECLARE
    -- Password hashes created via server.util.PasswordUtil (jBCrypt 0.4, cost 10)
    c_admin_hash CONSTANT TEXT := '$2a$10$ZpIbQgMfo0exXJVoiTM2qOYUSr4xlkXqoczFQjwfpDz33C35UJN7y';
    c_user_hash  CONSTANT TEXT := '$2a$10$uJWr1IDvoqFuMItCfmzG5e7S5LU6zEqVTmWFhbI9NiSDUnf.blITG';

    v_hai_id   BIGINT;
    v_minh_id  BIGINT;
    v_lan_id   BIGINT;
    v_tuan_id  BIGINT;
    v_an_id    BIGINT;
    v_mai_id   BIGINT;
    v_nam_id   BIGINT;
    v_vy_id    BIGINT;
    v_binh_id  BIGINT;
    v_chau_id  BIGINT;
    v_ngoc_id  BIGINT;
    v_dung_id  BIGINT;
    v_linh_id  BIGINT;
    v_phuc_id  BIGINT;
    v_khang_id BIGINT;

    v_dm_lan_2 BIGINT;
    v_dm_lan_4 BIGINT;

    v_group_plain BIGINT;
    v_group_enc   BIGINT;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = 'users'
    ) THEN
        RAISE EXCEPTION 'Chưa khởi tạo schema: hãy chạy script/database.sql trước khi seed';
    END IF;

    IF EXISTS (SELECT 1 FROM users) THEN
        RAISE EXCEPTION 'Bảng users đã có dữ liệu: seed_demo.sql chỉ chạy trên database mới tạo từ script/database.sql';
    END IF;

    -- =========================================================================
    -- 1. USERS (15 tài khoản phân bổ qua năm 2026; tháng 04 cố ý để 0 user để test biểu đồ)
    -- =========================================================================
    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('hai.admin', c_admin_hash, 'Lưu Chí Hải', 'Quận 5, TP.HCM', DATE '2005-02-14', 'MALE',
            'hai.admin@example.test', 'ACTIVE', 'ADMIN', TIMESTAMPTZ '2026-11-28T09:30:00+07', TIMESTAMPTZ '2026-01-05T08:00:00+07')
    RETURNING id INTO v_hai_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('minh.dev', c_user_hash, 'Trần Nguyễn Tuấn Minh', 'TP. Thủ Đức, TP.HCM', DATE '2005-08-20', 'MALE',
            'minh.dev@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-29T10:15:00+07', TIMESTAMPTZ '2026-01-20T09:00:00+07')
    RETURNING id INTO v_minh_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('lan.nguyen', c_user_hash, 'Nguyễn Thị Lan', 'Quận 10, TP.HCM', DATE '2005-03-08', 'FEMALE',
            'lan.nguyen@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-28T21:10:00+07', TIMESTAMPTZ '2026-02-10T10:00:00+07')
    RETURNING id INTO v_lan_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('tuan.pham', c_user_hash, 'Phạm Minh Tuấn', 'Quận 1, TP.HCM', DATE '2004-11-11', 'MALE',
            'tuan.pham@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-26T16:40:00+07', TIMESTAMPTZ '2026-03-14T11:30:00+07')
    RETURNING id INTO v_tuan_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('an.tran', c_user_hash, 'Trần Hoàng An', 'Biên Hòa, Đồng Nai', DATE '2004-12-01', 'MALE',
            'an.tran@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-27T18:05:00+07', TIMESTAMPTZ '2026-05-02T08:00:00+07')
    RETURNING id INTO v_an_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('mai.tran', c_user_hash, 'Trần Ngọc Mai', 'Quận Bình Thạnh, TP.HCM', DATE '2005-06-12', 'FEMALE',
            'mai.tran@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-25T14:20:00+07', TIMESTAMPTZ '2026-06-18T15:20:00+07')
    RETURNING id INTO v_mai_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('nam.nguyen', c_user_hash, 'Nguyễn Phương Nam', 'Quận Phú Nhuận, TP.HCM', DATE '2004-04-22', 'MALE',
            'nam.nguyen@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-25T14:00:00+07', TIMESTAMPTZ '2026-07-09T19:45:00+07')
    RETURNING id INTO v_nam_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('vy.le', c_user_hash, 'Lê Tường Vy', 'Quận Tân Bình, TP.HCM', DATE '2005-09-30', 'FEMALE',
            'vy.le@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-27T19:00:00+07', TIMESTAMPTZ '2026-08-22T13:10:00+07')
    RETURNING id INTO v_vy_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('binh.le', c_user_hash, 'Lê Thanh Bình', 'Dĩ An, Bình Dương', DATE '2005-07-19', 'OTHER',
            'binh.le@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-24T12:00:00+07', TIMESTAMPTZ '2026-09-01T09:00:00+07')
    RETURNING id INTO v_binh_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('chau.pham', c_user_hash, 'Phạm Minh Châu', 'Quận 7, TP.HCM', DATE '2005-05-25', 'FEMALE',
            'chau.pham@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-27T19:15:00+07', TIMESTAMPTZ '2026-10-01T00:00:00+07')
    RETURNING id INTO v_chau_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('ngoc.vo', c_user_hash, 'Võ Bảo Ngọc', 'Quận 3, TP.HCM', DATE '2005-11-02', 'FEMALE',
            'ngoc.vo@example.test', 'LOCKED', 'USER', TIMESTAMPTZ '2026-10-20T09:00:00+07', TIMESTAMPTZ '2026-10-15T14:00:00+07')
    RETURNING id INTO v_ngoc_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('dung.do', c_user_hash, 'Đỗ Anh Dũng', 'Bến Lức, Long An', DATE '2004-09-09', 'MALE',
            'dung.do@example.test', 'DELETED', 'USER', TIMESTAMPTZ '2026-11-01T07:00:00+07', TIMESTAMPTZ '2026-10-31T23:59:00+07')
    RETURNING id INTO v_dung_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('linh.ho', c_user_hash, 'Hồ Khánh Linh', 'Nha Trang, Khánh Hòa', DATE '2005-04-16', 'FEMALE',
            'linh.ho@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-28T22:00:00+07', TIMESTAMPTZ '2026-11-01T00:00:00+07')
    RETURNING id INTO v_linh_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('phuc.bui', c_user_hash, 'Bùi Hữu Phúc', NULL, NULL, NULL,
            'phuc.bui@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-11-25T15:00:00+07', TIMESTAMPTZ '2026-11-01T09:00:00+07')
    RETURNING id INTO v_phuc_id;

    INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, status, role, last_seen_at, created_at)
    VALUES ('khang.dang', c_user_hash, 'Đặng Gia Khang', 'Cần Thơ', DATE '2005-01-27', 'MALE',
            'khang.dang@example.test', 'ACTIVE', 'USER', TIMESTAMPTZ '2026-12-03T20:15:00+07', TIMESTAMPTZ '2026-12-03T20:15:00+07')
    RETURNING id INTO v_khang_id;

    -- =========================================================================
    -- 2. LOGIN HISTORY
    -- =========================================================================
    INSERT INTO login_history (user_id, login_time) VALUES
        (v_hai_id,  TIMESTAMPTZ '2026-01-05T08:05:00+07'),
        (v_minh_id, TIMESTAMPTZ '2026-01-20T09:05:00+07'),
        (v_lan_id,  TIMESTAMPTZ '2026-02-10T10:15:00+07'),
        (v_an_id,   TIMESTAMPTZ '2026-05-03T08:40:00+07'),
        (v_chau_id, TIMESTAMPTZ '2026-10-05T11:20:00+07'),
        (v_ngoc_id, TIMESTAMPTZ '2026-10-16T14:00:00+07'),
        (v_minh_id, TIMESTAMPTZ '2026-11-10T08:30:00+07'),
        (v_hai_id,  TIMESTAMPTZ '2026-11-18T09:10:00+07'),
        (v_lan_id,  TIMESTAMPTZ '2026-11-24T20:00:00+07'),
        (v_minh_id, TIMESTAMPTZ '2026-11-28T09:00:00+07'),
        (v_hai_id,  TIMESTAMPTZ '2026-11-28T09:30:00+07'),
        (v_minh_id, TIMESTAMPTZ '2026-11-29T10:15:00+07');

    -- =========================================================================
    -- 3. ACTIVITY LOGS (OPEN_APP đủ 12 tháng; tháng 04 và 07 = 0; lặp user cùng tháng để test DISTINCT)
    -- =========================================================================
    INSERT INTO activity_logs (user_id, action_type, session_id, created_at) VALUES
        (v_hai_id,   'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000001', TIMESTAMPTZ '2026-01-05T08:05:00+07'),
        (v_minh_id,  'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000002', TIMESTAMPTZ '2026-01-20T09:05:00+07'),
        (v_lan_id,   'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000003', TIMESTAMPTZ '2026-02-10T10:15:00+07'),
        (v_tuan_id,  'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000004', TIMESTAMPTZ '2026-03-14T11:35:00+07'),
        (v_an_id,    'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000005', TIMESTAMPTZ '2026-05-03T08:40:00+07'),
        (v_mai_id,   'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000006', TIMESTAMPTZ '2026-06-18T15:25:00+07'),
        (v_vy_id,    'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000007', TIMESTAMPTZ '2026-08-22T13:15:00+07'),
        (v_binh_id,  'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000008', TIMESTAMPTZ '2026-09-01T09:05:00+07'),
        (v_chau_id,  'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000009', TIMESTAMPTZ '2026-10-05T11:20:00+07'),
        (v_minh_id,  'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000010', TIMESTAMPTZ '2026-10-18T19:00:00+07'),
        -- Tháng 11: minh.dev mở 3 phiên, hai.admin mở 2 phiên, lan.nguyen & an.tran mỗi người 1 phiên -> DISTINCT = 4
        (v_minh_id,  'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000011', TIMESTAMPTZ '2026-11-10T08:30:00+07'),
        (v_hai_id,   'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000012', TIMESTAMPTZ '2026-11-18T09:10:00+07'),
        (v_lan_id,   'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000013', TIMESTAMPTZ '2026-11-24T20:00:00+07'),
        (v_an_id,    'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000014', TIMESTAMPTZ '2026-11-27T18:05:00+07'),
        (v_minh_id,  'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000015', TIMESTAMPTZ '2026-11-28T09:00:00+07'),
        (v_hai_id,   'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000016', TIMESTAMPTZ '2026-11-28T09:30:00+07'),
        (v_minh_id,  'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000017', TIMESTAMPTZ '2026-11-29T10:15:00+07'),
        (v_khang_id, 'OPEN_APP', UUID 'a0000000-0000-4000-8000-000000000018', TIMESTAMPTZ '2026-12-03T20:15:00+07');

    -- =========================================================================
    -- 4. FRIENDSHIPS & FRIEND REQUESTS & USER BLOCKS (Đồ thị FOF cho minh.dev: 3 trực tiếp, 3 FOF)
    -- =========================================================================
    INSERT INTO friendships (user_id_1, user_id_2, created_at) VALUES
        (LEAST(v_hai_id, v_minh_id),  GREATEST(v_hai_id, v_minh_id),  TIMESTAMPTZ '2026-01-22T10:00:00+07'),
        (LEAST(v_minh_id, v_lan_id),  GREATEST(v_minh_id, v_lan_id),  TIMESTAMPTZ '2026-02-12T12:00:00+07'),
        (LEAST(v_minh_id, v_an_id),   GREATEST(v_minh_id, v_an_id),   TIMESTAMPTZ '2026-05-05T14:00:00+07'),
        -- Bạn bậc 2 của minh.dev qua lan.nguyen (chau.pham, linh.ho) và an.tran (chau.pham, binh.le)
        (LEAST(v_lan_id, v_chau_id),  GREATEST(v_lan_id, v_chau_id),  TIMESTAMPTZ '2026-10-03T11:00:00+07'),
        (LEAST(v_lan_id, v_linh_id),  GREATEST(v_lan_id, v_linh_id),  TIMESTAMPTZ '2026-11-02T09:00:00+07'),
        (LEAST(v_an_id, v_chau_id),   GREATEST(v_an_id, v_chau_id),   TIMESTAMPTZ '2026-10-04T15:00:00+07'),
        (LEAST(v_an_id, v_binh_id),   GREATEST(v_an_id, v_binh_id),   TIMESTAMPTZ '2026-09-05T16:00:00+07'),
        -- Các cặp bạn phụ cho thống kê FOF đa dạng
        (LEAST(v_tuan_id, v_mai_id),  GREATEST(v_tuan_id, v_mai_id),  TIMESTAMPTZ '2026-06-20T10:00:00+07'),
        (LEAST(v_nam_id, v_vy_id),    GREATEST(v_nam_id, v_vy_id),    TIMESTAMPTZ '2026-08-25T18:00:00+07');

    INSERT INTO friend_requests (sender_id, receiver_id, status, created_at) VALUES
        (v_hai_id,  v_minh_id, 'ACCEPTED', TIMESTAMPTZ '2026-01-21T09:00:00+07'),
        (v_minh_id, v_lan_id,  'ACCEPTED', TIMESTAMPTZ '2026-02-11T09:00:00+07'),
        (v_an_id,   v_minh_id, 'ACCEPTED', TIMESTAMPTZ '2026-05-04T09:00:00+07'),
        -- Lời mời PENDING hiển thị sẵn trong tab Lời mời kết bạn của minh.dev
        (v_phuc_id, v_minh_id, 'PENDING',  TIMESTAMPTZ '2026-11-26T09:00:00+07'),
        (v_linh_id, v_minh_id, 'PENDING',  TIMESTAMPTZ '2026-11-28T11:30:00+07'),
        (v_ngoc_id, v_lan_id,  'REJECTED', TIMESTAMPTZ '2026-10-16T08:00:00+07');

    -- Chặn: binh.le chặn khang.dang; tuan.pham chặn minh.dev (kiểm thử ẩn khi tìm kiếm user)
    INSERT INTO user_blocks (blocker_id, blocked_id, created_at) VALUES
        (v_binh_id, v_khang_id, TIMESTAMPTZ '2026-12-04T08:00:00+07'),
        (v_tuan_id, v_minh_id,  TIMESTAMPTZ '2026-11-15T10:00:00+07');

    -- =========================================================================
    -- 5. DIRECT MESSAGES, CONVERSATION CLEARS (Watermark), MESSAGE HIDDEN
    -- =========================================================================
    INSERT INTO direct_messages (sender_id, receiver_id, content, is_read, created_at) VALUES
        (v_hai_id,  v_minh_id, 'Script database.sql đã chạy sạch 13 bảng trên PostgreSQL 16+.', TRUE,  TIMESTAMPTZ '2026-11-20T10:15:00+07'),
        (v_minh_id, v_hai_id,  'Mình đã hoàn thiện khung TCP Socket + Gson 5 trường rồi nhé.',  TRUE,  TIMESTAMPTZ '2026-11-20T10:18:00+07'),
        (v_hai_id,  v_minh_id, 'Tối nay mình kiểm thử lại Admin thống kê FOF và biểu đồ.',     FALSE, TIMESTAMPTZ '2026-11-28T09:35:00+07');

    -- Hội thoại minh.dev <-> lan.nguyen (5 tin nhắn để minh họa watermark & xóa lẻ)
    INSERT INTO direct_messages (sender_id, receiver_id, content, is_read, created_at)
    VALUES (v_lan_id, v_minh_id, 'Tin cũ 1 trước khi xóa lịch sử 1 phía.', TRUE, TIMESTAMPTZ '2026-10-20T14:00:00+07');

    INSERT INTO direct_messages (sender_id, receiver_id, content, is_read, created_at)
    VALUES (v_minh_id, v_lan_id, 'Tin cũ 2 ngay mốc watermark của Minh.', TRUE, TIMESTAMPTZ '2026-10-20T14:02:00+07')
    RETURNING id INTO v_dm_lan_2;

    INSERT INTO direct_messages (sender_id, receiver_id, content, is_read, created_at)
    VALUES (v_lan_id, v_minh_id, 'Chiều nay họp nhóm lúc 19h nhé Minh.', TRUE, TIMESTAMPTZ '2026-11-25T14:10:00+07');

    INSERT INTO direct_messages (sender_id, receiver_id, content, is_read, created_at)
    VALUES (v_minh_id, v_lan_id, 'Tin nhắn này bị Minh ẩn riêng phía mình.', TRUE, TIMESTAMPTZ '2026-11-25T14:12:00+07')
    RETURNING id INTO v_dm_lan_4;

    INSERT INTO direct_messages (sender_id, receiver_id, content, is_read, created_at)
    VALUES (v_lan_id, v_minh_id, 'Nhận được lịch họp rồi, cảm ơn Minh!', TRUE, TIMESTAMPTZ '2026-11-25T14:15:00+07');

    -- Watermark: minh.dev xóa hội thoại với lan.nguyen tới v_dm_lan_2; lan.nguyen vẫn giữ nguyên
    INSERT INTO conversation_clears (user_id, partner_id, last_cleared_message_id, cleared_at)
    VALUES (v_minh_id, v_lan_id, v_dm_lan_2, TIMESTAMPTZ '2026-10-21T08:00:00+07');

    -- Xóa lẻ: minh.dev ẩn riêng tin nhắn v_dm_lan_4 phía mình
    INSERT INTO message_hidden (message_id, user_id, hidden_at)
    VALUES (v_dm_lan_4, v_minh_id, TIMESTAMPTZ '2026-11-25T14:16:00+07');

    INSERT INTO direct_messages (sender_id, receiver_id, content, is_read, created_at) VALUES
        (v_an_id,   v_minh_id, 'An đã kiểm tra luồng kết bạn và thông báo online.', TRUE, TIMESTAMPTZ '2026-11-27T18:10:00+07'),
        (v_minh_id, v_an_id,   'Ok An, lát mình test gửi lời mời qua TCP luôn.',      TRUE, TIMESTAMPTZ '2026-11-27T18:12:00+07'),
        -- Bằng chứng tin nhắn đến cho spam_reports (reported -> reporter)
        (v_nam_id,  v_phuc_id, 'Nhận ưu đãi giảm giá sốc tại đây ngay hôm nay!',    FALSE, TIMESTAMPTZ '2026-11-25T14:05:00+07'),
        (v_vy_id,   v_chau_id, 'Truy cập đường dẫn lạ để nhận quà tặng.',            FALSE, TIMESTAMPTZ '2026-11-27T19:01:00+07');

    -- =========================================================================
    -- 6. CHAT GROUPS, GROUP MEMBERS & GROUP MESSAGES
    -- =========================================================================
    INSERT INTO chat_groups (group_name, created_by, is_encrypted, wrapped_encryption_key, created_at)
    VALUES ('Nhóm Đồ Án Java 21', v_hai_id, FALSE, NULL, TIMESTAMPTZ '2026-10-10T09:00:00+07')
    RETURNING id INTO v_group_plain;

    INSERT INTO group_members (group_id, user_id, is_admin, joined_at) VALUES
        (v_group_plain, v_hai_id,  TRUE,  TIMESTAMPTZ '2026-10-10T09:00:00+07'),
        (v_group_plain, v_minh_id, TRUE,  TIMESTAMPTZ '2026-10-10T09:05:00+07'),
        (v_group_plain, v_lan_id,  FALSE, TIMESTAMPTZ '2026-10-10T09:10:00+07'),
        (v_group_plain, v_an_id,   FALSE, TIMESTAMPTZ '2026-10-10T09:15:00+07');

    INSERT INTO group_messages (group_id, sender_id, content, iv, created_at) VALUES
        (v_group_plain, v_hai_id,  'Chào cả nhóm, chúng ta chốt cấu trúc gói tin TCP JSON nhé.', NULL, TIMESTAMPTZ '2026-11-15T10:00:00+07'),
        (v_group_plain, v_minh_id, 'Đã hoàn tất SocketAction và toàn bộ 16 DTO records.',          NULL, TIMESTAMPTZ '2026-11-22T15:30:00+07'),
        (v_group_plain, v_lan_id,  'Giao diện danh sách bạn bè và chat nhóm hoạt động ổn định.',  NULL, TIMESTAMPTZ '2026-11-24T20:15:00+07'),
        (v_group_plain, v_an_id,   'Sẵn sàng chạy kiểm thử tích hợp E2E.',                        NULL, TIMESTAMPTZ '2026-11-27T18:20:00+07');

    -- Nhóm mã hóa minh họa cho màn hình Admin (không chứa tin nhắn seed giả tránh lỗi giải mã khi đổi KEK)
    INSERT INTO chat_groups (group_name, created_by, is_encrypted, wrapped_encryption_key, created_at)
    VALUES ('Nhóm Tài Liệu Nội Bộ', v_hai_id, TRUE, 'SEED_DEMO_ENVELOPE_REQUIRES_LIVE_KEY', TIMESTAMPTZ '2026-11-05T11:00:00+07')
    RETURNING id INTO v_group_enc;

    INSERT INTO group_members (group_id, user_id, is_admin, joined_at) VALUES
        (v_group_enc, v_hai_id,  TRUE,  TIMESTAMPTZ '2026-11-05T11:00:00+07'),
        (v_group_enc, v_chau_id, FALSE, TIMESTAMPTZ '2026-11-05T11:05:00+07'),
        (v_group_enc, v_linh_id, FALSE, TIMESTAMPTZ '2026-11-05T11:10:00+07');

    -- =========================================================================
    -- 7. SPAM REPORTS (Mỗi cặp đã có DM từ reported -> reporter làm bằng chứng)
    -- =========================================================================
    INSERT INTO spam_reports (reporter_id, reported_id, reason, created_at) VALUES
        (v_phuc_id, v_nam_id, 'Gửi tin nhắn quảng cáo hàng loạt liên tục.', TIMESTAMPTZ '2026-11-25T14:20:00+07'),
        (v_chau_id, v_vy_id,  'Nhắn tin làm phiền và gửi liên kết lạ.',     TIMESTAMPTZ '2026-11-27T19:05:00+07');
END;
$$;

COMMIT;
