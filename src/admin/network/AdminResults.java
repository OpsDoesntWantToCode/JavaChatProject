package admin.network;

import java.util.List;
import shared.dto.GroupDTO;
import shared.dto.GroupMemberDTO;
import shared.dto.MonthCountDTO;
import shared.dto.UserDTO;

/** Các kết quả ghép phía client cho phản hồi {@code ADMIN_*} có nhiều khóa. */
public final class AdminResults {
    private AdminResults() {
    }

    public record StatusChangeResult(UserDTO user, boolean sessionRevoked) { }

    public record SpamLockResult(long reportId, UserDTO user, boolean sessionRevoked) { }

    public record GroupDetailResult(GroupDTO group, List<GroupMemberDTO> members) { }

    public record ChartResult(int year, List<MonthCountDTO> months, List<Integer> years) { }
}
