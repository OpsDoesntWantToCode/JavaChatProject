package server.handler;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.Objects;
import server.network.ClientSession;
import server.service.DirectChatService;
import server.service.LlmService;
import shared.SocketAction;
import shared.SocketRequest;
import shared.SocketResponse;
import shared.dto.DmHistoryRequestDTO;
import shared.dto.DmSearchLocalRequestDTO;
import shared.dto.GlobalSearchRequestDTO;
import shared.dto.HideMessagesRequestDTO;
import shared.dto.LlmSuggestRequestDTO;
import shared.dto.SendDirectMessageRequestDTO;
import shared.dto.SpamReportRequestDTO;
import shared.dto.UserTargetDTO;

/**
 * Handler socket cho 10 action Chat 1-1, Tìm kiếm, Báo cáo Spam &amp; Gợi ý LLM.
 */
public final class DirectChatHandlers {
    private final DirectChatService dmService;
    private final LlmService llmService;
    private final Gson gson;

    public DirectChatHandlers(DirectChatService dmService, LlmService llmService, Gson gson) {
        this.dmService = Objects.requireNonNull(dmService, "dmService");
        this.llmService = Objects.requireNonNull(llmService, "llmService");
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    public SocketResponse handleConversationList(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.DM_CONVERSATION_LIST, () ->
                HandlerSupport.obj("conversations", gson.toJsonTree(dmService.listConversations(session.userId()))));
    }

    public SocketResponse handleSend(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.DM_SEND, () -> {
            SendDirectMessageRequestDTO dto = HandlerSupport.parse(gson, req, SendDirectMessageRequestDTO.class, true);
            return HandlerSupport.obj("message", gson.toJsonTree(dmService.sendMessage(session.userId(), dto)));
        });
    }

    public SocketResponse handleHistory(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.DM_HISTORY, () -> {
            DmHistoryRequestDTO dto = HandlerSupport.parse(gson, req, DmHistoryRequestDTO.class, true);
            return HandlerSupport.obj("messages", gson.toJsonTree(dmService.getHistory(session.userId(), dto)));
        });
    }

    public SocketResponse handleMarkRead(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.DM_MARK_READ, () -> {
            UserTargetDTO dto = HandlerSupport.parse(gson, req, UserTargetDTO.class, true);
            int updated = dmService.markRead(session.userId(), dto == null ? 0L : dto.targetUserId());
            JsonObject out = new JsonObject();
            out.addProperty("updatedCount", updated);
            return out;
        });
    }

    public SocketResponse handleClearAll(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.DM_CLEAR_ALL, () -> {
            UserTargetDTO dto = HandlerSupport.parse(gson, req, UserTargetDTO.class, true);
            long partnerId = dto == null ? 0L : dto.targetUserId();
            long cutoff = dmService.clearAll(session.userId(), partnerId);
            JsonObject out = new JsonObject();
            out.addProperty("partnerId", partnerId);
            out.addProperty("lastClearedMessageId", cutoff);
            return out;
        });
    }

    public SocketResponse handleHideMessages(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.DM_HIDE_MESSAGES, () -> {
            HideMessagesRequestDTO dto = HandlerSupport.parse(gson, req, HideMessagesRequestDTO.class, true);
            int count = dmService.hideMessages(session.userId(), dto);
            JsonObject out = new JsonObject();
            out.addProperty("hiddenCount", count);
            return out;
        });
    }

    public SocketResponse handleSearchLocal(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.DM_SEARCH_LOCAL, () -> {
            DmSearchLocalRequestDTO dto = HandlerSupport.parse(gson, req, DmSearchLocalRequestDTO.class, true);
            return HandlerSupport.obj("messages", gson.toJsonTree(dmService.searchLocal(session.userId(), dto)));
        });
    }

    public SocketResponse handleSearchGlobal(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.SEARCH_GLOBAL, () -> {
            GlobalSearchRequestDTO dto = HandlerSupport.parse(gson, req, GlobalSearchRequestDTO.class, true);
            return HandlerSupport.obj("hits", gson.toJsonTree(dmService.searchGlobal(session.userId(), dto)));
        });
    }

    public SocketResponse handleSpamReport(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.SPAM_REPORT_SUBMIT, () -> {
            SpamReportRequestDTO dto = HandlerSupport.parse(gson, req, SpamReportRequestDTO.class, true);
            return HandlerSupport.obj("report", gson.toJsonTree(dmService.submitSpamReport(session.userId(), dto)));
        });
    }

    public SocketResponse handleLlmSuggest(SocketRequest req, ClientSession session) {
        return HandlerSupport.respond(SocketAction.LLM_SUGGEST, () -> {
            LlmSuggestRequestDTO dto = HandlerSupport.parse(gson, req, LlmSuggestRequestDTO.class, true);
            return gson.toJsonTree(llmService.suggest(dto));
        });
    }
}
