package com.seecha.match;

import com.seecha.chat.TopicRules;
import com.seecha.chat.TopicStory;
import com.seecha.dao.ProfileDao.Profile;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class MatchQueue {
    public static final MatchQueue INSTANCE = new MatchQueue();
    public static final int CAPACITY = 4;
    private static final long WAIT_MS = Duration.ofMinutes(4).toMillis();
    private static final long ROOM_MS = Duration.ofMinutes(60).toMillis();
    private static final long MIN_JOIN_REMAINING_MS = Duration.ofMinutes(1).toMillis();
    private static final String ONE_PARTICIPANT_NOTICE = "참여자가 한 명만 남아 대화가 종료됐어요.";
    private static final int MAX_SYSTEM_MESSAGES = 120;
    private static final long INACTIVE_MS = Duration.ofMinutes(2).toMillis();
    private final List<Group> groups = new ArrayList<>();
    private final Map<Long, Group> memberships = new HashMap<>();
    private long nextRevision;
    private final Map<Long, RecentPartners> recentPartners = new HashMap<>();
    private final Map<Long, ClosedRoom> ended = new HashMap<>();
    private int topicCursor;
    private List<TopicStory> availableTopics = List.of();

    public synchronized void tick(long now) {
        advance(now);
    }

    public synchronized void useTopics(List<TopicStory> topics) {
        useManualTopics(topics.stream().filter(topic -> TopicRules.eligible(topic.opening())).distinct().toList());
    }

    public synchronized void useManualTopics(List<TopicStory> topics) {
        var shuffled = new ArrayList<>(topics);
        java.util.Collections.shuffle(shuffled);
        availableTopics = List.copyOf(shuffled);
        topicCursor = 0;
    }

    // 참여 가능한 방을 비교하고, 기존 참여자와의 평균 차이 점수가 가장 높은 방을 선택한다.
    public synchronized Snapshot join(long memberId, Profile profile, String nickname, long now, Set<Long> excludedPartners) {
        Snapshot current = status(memberId, now);
        if (!current.state().equals("idle")) {
            return current;
        }
        ended.remove(memberId);
        Group best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        var recent = recentPartners.get(memberId);
        for (Group group : groups) {
            if (group.members.size() >= CAPACITY
                    || group.members.keySet().stream().anyMatch(excludedPartners::contains)
                    || (group.startedAt != 0 && now - group.startedAt >= ROOM_MS - MIN_JOIN_REMAINING_MS)
                    || group.members.values().stream().anyMatch(member -> member.nickname.equalsIgnoreCase(nickname))) {
                continue;
            }
            double score = group.members.values().stream()
                    .mapToInt(member -> difference(profile, member.profile)).average().orElse(0);
            if (recent != null && group.members.keySet().stream().anyMatch(recent.members()::contains)) {
                score -= 1;
            }
            if (score > bestScore) {
                best = group;
                bestScore = score;
            }
        }
        if (best == null) {
            best = new Group();
            groups.add(best);
        }
        var joiningMember = new Member(profile, nickname, now);
        // 중도 입장자는 입장 이후 메시지와 입장 시점부터 공개된 보조 질문을 볼 수 있다.
        joiningMember.visibleFrom = best.nextMessage;
        joiningMember.firstVisibleQuestion = Math.max(1, best.questionIndex);
        best.members.put(memberId, joiningMember);
        if (best.startedAt != 0) {
            append(best, null, nickname + "님이 들어왔어요.", now);
        }
        best.questionVotes.clear();
        best.endVotes.clear();
        memberships.put(memberId, best);
        best.members.values().forEach(member -> member.ready = false);
        if (best.startedAt == 0 && best.members.size() == 2) {
            best.deadline = now + WAIT_MS;
        }
        best.revision = ++nextRevision;
        return snapshot(best, memberId, now);
    }

    public synchronized Snapshot status(long memberId, long now) {
        Group group = memberships.get(memberId);
        if (group != null && group.startedAt == 0) {
            group.members.get(memberId).lastSeen = now;
        }
        advance(now);
        return snapshot(memberships.get(memberId), memberId, now);
    }

    public synchronized Snapshot ready(long memberId, boolean ready, long revision, long now) {
        status(memberId, now);
        Group group = memberships.get(memberId);
        if (group != null && group.startedAt == 0 && group.members.size() >= 2 && group.revision == revision) {
            group.members.get(memberId).ready = ready;
            if (group.members.values().stream().allMatch(member -> member.ready)) {
                start(group, now);
            }
        }
        return snapshot(group, memberId, now);
    }

    public synchronized Snapshot cancel(long memberId, long now) {
        advance(now);
        Group group = memberships.get(memberId);
        if (group != null) {
            String nickname = group.members.get(memberId).nickname;
            rememberPartners(group, memberId, now);
            remove(group, memberId);
            if (group.members.isEmpty()) {
                finish(group, now);
                groups.remove(group);
            } else if (closeIfAlone(group, now)) {
                groups.remove(group);
            } else if (group.startedAt != 0) {
                append(group, null, nickname + "님이 나갔어요.", now);
            }
        }
        return snapshot(null, memberId, now);
    }

    // 소켓에는 변경 여부만 알려주고, 실제 데이터는 기존 참여자별 조회에서 제공한다.
    public synchronized RoomVersion roomVersion(long memberId, long now) {
        Group group = memberships.get(memberId);
        if (group == null || group.startedAt == 0) return null;
        group.members.get(memberId).lastSeen = now;
        return new RoomVersion(group.roomKey, group.revision, group.nextMessage);
    }

    public synchronized List<Message> messageDelta(long memberId, RoomVersion previous, RoomVersion current) {
        var group = memberships.get(memberId);
        if (group == null || group.roomKey != current.key() || group.revision != current.revision()
                || group.nextMessage != current.nextMessage() || previous.revision() != current.revision()) return List.of();
        long from = Math.max(previous.nextMessage(), group.members.get(memberId).visibleFrom);
        List<Message> messages = new ArrayList<>();
        for (int index = group.messages.size() - 1; index >= 0; index--) {
            var message = group.messages.get(index);
            if (message.sequence() < from) break;
            if (message.nickname() == null || messages.size() == 40) return List.of();
            messages.add(message);
        }
        java.util.Collections.reverse(messages);
        return messages;
    }

    public record RoomVersion(long key, long revision, long nextMessage) {}

    public synchronized Room room(long memberId, long now) {
        advance(now);
        Group group = memberships.get(memberId);
        if (group == null || group.startedAt == 0) {
            var closed = ended.get(memberId);
            return closed == null ? null : Room.closed(closed.notice(), closed.conversationId());
        }
        // 조회 요청으로 접속 상태를 갱신하고, 이 사용자에게 보이는 범위만 응답에 담는다.
        Member member = group.members.get(memberId);
        member.lastSeen = now;
        List<RevealedQuestion> questions = new ArrayList<>();
        for (int index = member.firstVisibleQuestion; index <= group.questionIndex; index++) {
            var stage = group.topic.stages().get(index - 1);
            questions.add(new RevealedQuestion(index, stage.scenario(), stage.question(), stage.title(), index == group.questionIndex));
        }
        return new Room(false, group.topic.opening(), group.topic.category(), group.topic.title(), group.topic.openingTitle(), List.copyOf(questions),
                group.questionIndex + 1, Math.max(0, (group.startedAt + ROOM_MS - now + 999) / 1000), group.revision, group.roomKey, group.conversationId,
                group.members.values().stream().map(item -> new Participant(item.nickname, item.profile)).toList(),
                group.messages.stream().filter(message -> message.sequence() >= member.visibleFrom).toList(),
                group.questionVotes.size(), group.questionVotes.contains(memberId),
                group.endVotes.size(), group.endVotes.contains(memberId), member.nickname, "");
    }

    public synchronized SendResult checkSend(long memberId, long roomKey, UUID requestId, long now) {
        advance(now);
        Group group = memberships.get(memberId);
        if (group == null || group.startedAt == 0 || group.roomKey != roomKey) {
            return SendResult.ROOM_CHANGED;
        }
        if (group.sentRequests.getOrDefault(memberId, Set.of()).contains(requestId)) {
            return SendResult.SENT;
        }
        if (now - group.members.get(memberId).lastMessageAt < 750 || group.messages.size() - group.systemMessages >= 4000) {
            return SendResult.LIMITED;
        }
        return SendResult.NEW;
    }

    public synchronized SendResult send(long memberId, String text, long roomKey, UUID requestId, long now) {
        // 외부 검사 중 방 상태가 바뀔 수 있으므로 메시지를 저장하기 직전에 다시 확인한다.
        SendResult result = checkSend(memberId, roomKey, requestId, now);
        if (result != SendResult.NEW) {
            return result;
        }
        Group group = memberships.get(memberId);
        Member member = group.members.get(memberId);
        member.lastMessageAt = now;
        append(group, memberId, member.nickname, text, now);
        group.sentRequests.computeIfAbsent(memberId, ignored -> new HashSet<>()).add(requestId);
        return SendResult.SENT;
    }

    public synchronized void vote(long memberId, boolean ending, boolean agree, long revision, long now) {
        advance(now);
        Group group = memberships.get(memberId);
        if (group == null || group.startedAt == 0 || group.members.size() < 2 || group.revision != revision
                || (!ending && group.questionIndex >= 3)) {
            return;
        }
        // 보조 질문 공개와 조기 종료의 동의는 각각 사용자별로 기록한다.
        Member voter = group.members.get(memberId);
        if (now - voter.lastVoteAt < 1000) return;
        voter.lastVoteAt = now;
        var votes = ending ? group.endVotes : group.questionVotes;
        if (!agree) {
            if (!votes.isEmpty()) {
                votes.clear();
                group.revision = ++nextRevision;
            }
            return;
        }
        if (!votes.add(memberId)) {
            return;
        }
        String action = ending ? "조기 종료" : "보조 질문 공개";
        String nickname = group.members.get(memberId).nickname;
        String notice = votes.size() == 1 ? nickname + "님이 " + action + "를 요청했습니다."
                : nickname + "님이 " + action + "에 동의했습니다.";
        append(group, null, notice, now);
        if (votes.size() == group.members.size()) {
            if (ending) {
                finish(group, now, notice);
                groups.remove(group);
            } else {
                group.questionIndex++;
                group.questionVotes.clear();
                group.revision = ++nextRevision;
                append(group, null, "다음 보조 질문이 공개됐어요.", now);
            }
        }
    }

    private void start(Group group, long now) {
        if (availableTopics.isEmpty()) {
            return;
        }
        group.startedAt = now;
        group.roomKey = ++nextRevision;
        group.topic = availableTopics.get(topicCursor);
        for (Member member : group.members.values()) {
            append(group, null, member.nickname + "님이 들어왔어요.", now);
        }
        topicCursor = (topicCursor + 1) % availableTopics.size();
    }

    private boolean closeIfAlone(Group group, long now) {
        if (group.startedAt == 0 || group.members.size() != 1) return false;
        finish(group, now, ONE_PARTICIPANT_NOTICE);
        return true;
    }

    private void finish(Group group, long now) {
        finish(group, now, "");
    }

    private void finish(Group group, long now, String notice) {
        group.messages.clear();
        group.sentRequests.clear();
        group.questionVotes.clear();
        group.endVotes.clear();
        group.members.keySet().forEach(id -> {
            rememberPartners(group, id, now);
            memberships.remove(id);
            ended.put(id, new ClosedRoom(now, notice, group.conversationId));
        });
        group.members.clear();
    }

    private static void append(Group group, String nickname, String text, long now) {
        append(group, 0, nickname, text, now);
    }

    private static void append(Group group, long senderId, String nickname, String text, long now) {
        if (nickname == null) {
            if (group.systemMessages == MAX_SYSTEM_MESSAGES) {
                for (int index = 0; index < group.messages.size(); index++) {
                    if (group.messages.get(index).nickname() == null) {
                        group.messages.remove(index);
                        break;
                    }
                }
            } else {
                group.systemMessages++;
            }
        }
        group.messages.add(new Message(group.nextMessage++, senderId, nickname, text, now));
    }

    // 대기 마감, 접속 끊김, 대화 시간 만료를 서버 시간으로 처리한다.
    private void advance(long now) {
        ended.values().removeIf(room -> now - room.endedAt() >= ROOM_MS);
        recentPartners.values().removeIf(recent -> now - recent.recordedAt() >= ROOM_MS);
        groups.removeIf(group -> {
            var expired = group.members.entrySet().stream()
                    .filter(entry -> now - entry.getValue().lastSeen >= INACTIVE_MS)
                    .map(Map.Entry::getKey).toList();
            if (group.startedAt != 0) {
                if (expired.size() == group.members.size() || now - group.startedAt >= ROOM_MS) {
                    finish(group, now);
                    return true;
                }
                boolean hadVote = !group.questionVotes.isEmpty() || !group.endVotes.isEmpty();
                for (long id : expired) {
                    String nickname = group.members.get(id).nickname;
                    rememberPartners(group, id, now);
                    remove(group, id);
                    append(group, null, nickname + "님의 연결이 끊겨 퇴장했어요.", now);
                }
                if (closeIfAlone(group, now)) return true;
                if (!expired.isEmpty() && hadVote) {
                    append(group, null, "참여자가 바뀌어 진행 중이던 투표가 취소됐어요.", now);
                }
                return false;
            }
            expired.forEach(id -> remove(group, id));
            if (!availableTopics.isEmpty() && group.members.size() >= 2
                    && (now >= group.deadline || group.members.values().stream().allMatch(member -> member.ready))) {
                start(group, now);
            }
            return group.members.isEmpty();
        });
    }

    private void rememberPartners(Group group, long memberId, long now) {
        if (group.startedAt == 0 || group.members.size() < 2) return;
        var peers = new HashSet<>(group.members.keySet());
        peers.remove(memberId);
        recentPartners.put(memberId, new RecentPartners(now, Set.copyOf(peers)));
    }

    private void remove(Group group, long memberId) {
        group.members.remove(memberId);
        group.sentRequests.remove(memberId);
        group.questionVotes.clear();
        group.endVotes.clear();
        memberships.remove(memberId);
        group.members.values().forEach(member -> member.ready = false);
        if (group.members.size() < 2) {
            group.deadline = 0;
        }
        group.revision = ++nextRevision;
    }

    private Snapshot snapshot(Group group, long memberId, long now) {
        if (group == null) {
            return new Snapshot("idle", 0, 0, 0, false, 0, List.of(), !availableTopics.isEmpty());
        }
        int ready = (int) group.members.values().stream().filter(member -> member.ready).count();
        int remaining = (int) Math.max(0, (group.deadline - now + 999) / 1000);
        List<Readiness> participants = group.startedAt == 0 ? group.members.entrySet().stream()
                .map(entry -> new Readiness(entry.getValue().nickname, entry.getKey() == memberId,
                        entry.getValue().ready)).toList() : List.of();
        return new Snapshot(group.startedAt == 0 ? "waiting" : "started", group.members.size(),
                ready, remaining, group.members.get(memberId).ready, group.revision, participants, !availableTopics.isEmpty());
    }

    // 성장 지역·생활 단계·분야의 차이는 2점, 나이대·MBTI의 차이는 1점이다.
    private static int difference(Profile a, Profile b) {
        return different(a.ageGroup(), b.ageGroup())
                + different(a.mbti(), b.mbti())
                + 2 * different(a.childhoodRegion(), b.childhoodRegion())
                + 2 * different(a.lifeStage(), b.lifeStage()) + 2 * different(a.field(), b.field());
    }

    private static int different(String a, String b) {
        return a != null && b != null && !a.equals("모름") && !b.equals("모름") && !a.equals(b) ? 1 : 0;
    }

    private static final class Group {
        final Map<Long, Member> members = new LinkedHashMap<>();
        long deadline;
        long startedAt;
        final UUID conversationId = UUID.randomUUID();
        long roomKey;
        final Map<Long, Set<UUID>> sentRequests = new HashMap<>();
        long revision;
        int systemMessages;
        long nextMessage = 1;
        int questionIndex;
        TopicStory topic;
        final List<Message> messages = new ArrayList<>();
        final java.util.Set<Long> questionVotes = new java.util.HashSet<>();
        final java.util.Set<Long> endVotes = new java.util.HashSet<>();

    }

    private static final class Member {
        final Profile profile;
        final String nickname;
        long lastSeen;
        long lastVoteAt;
        long visibleFrom;
        int firstVisibleQuestion;
        long lastMessageAt;
        boolean ready;

        Member(Profile profile, String nickname, long now) {
            this.profile = profile;
            this.nickname = nickname;
            lastSeen = now;
        }
    }

    public enum SendResult { NEW, SENT, LIMITED, ROOM_CHANGED }

    public record Message(long sequence, long senderId, String nickname, String text, long sentAt) {}

    private record RecentPartners(long recordedAt, Set<Long> members) {}

    private record ClosedRoom(long endedAt, String notice, UUID conversationId) {}

    public record Participant(String nickname, Profile profile) {}

    public record RevealedQuestion(int number, String scenario, String text, String title, boolean current) {}

    public record Room(boolean ended, String scenario, String category, String storyTitle, String openingTitle, List<RevealedQuestion> questions, int step, long remainingSeconds,
                       long revision, long roomKey, UUID conversationId, List<Participant> participants, List<Message> messages,
                       int questionVotes, boolean questionVoted, int endVotes, boolean endVoted, String nickname, String endNotice) {
        static Room closed(String notice, UUID conversationId) {
            return new Room(true, "", "", "", "", List.of(), 0, 0, 0, 0, conversationId, List.of(), List.of(), 0, false, 0, false, "", notice);
        }
    }

    public record Readiness(String nickname, boolean self, boolean ready) {}
    public record Snapshot(String state, int count, int readyCount, int remainingSeconds, boolean ready,
                           long revision, List<Readiness> participants, boolean topicAvailable) {}
}
