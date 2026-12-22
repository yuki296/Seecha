<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:url var="matchUrl" value="/match"/>
<c:url var="homeUrl" value="/"/>
<c:url var="perspectivesUrl" value="/perspectives">
    <c:param name="conversation" value="${conversationId}"/>
</c:url>
<c:choose>
    <c:when test="${roomEnded}">
        <section id="room-state" data-ended="true" class="py-4">
            <h2>대화가 종료됐어요</h2>
            <c:if test="${not empty endNotice}"><p><c:out value="${endNotice}"/></p></c:if>
            <p>채팅 기록을 삭제했어요.</p>
            <a class="btn btn-outline-dark" href="<c:out value='${perspectivesUrl}'/>">내 관점 비교</a>
            <a class="btn btn-dark" href="<c:out value='${matchUrl}'/>">다시 매칭하기</a>
            <a class="btn btn-outline-dark" href="<c:out value='${homeUrl}'/>">홈으로</a>
        </section>
    </c:when>
    <c:otherwise>
        <section id="room-state" data-ended="false" data-nickname="<c:out value='${room.nickname}'/>" data-votes="${room.questionVotes gt 0 or room.endVotes gt 0}" data-step="${room.step}" data-room-key="<c:out value='${room.roomKey}'/>" data-revision="<c:out value='${room.revision}'/>">
            <div class="d-flex justify-content-between align-items-center mb-2">
                <strong><c:out value="${room.step}"/>/4</strong>
                <button type="button" class="btn btn-link p-0 text-reset" data-panel="people">참여자 <c:out value="${room.participants.size()}"/> / <c:out value="${roomCapacity}"/>명</button>
                <span>남은 시간 <span id="room-countdown" data-seconds="${remainingSeconds}"><c:out value="${remainingLabel}"/></span></span>
            </div>
            <p id="room-ending-soon" class="small mb-2"<c:if test="${remainingSeconds gt 300}"> hidden</c:if>>대화 종료까지 5분 이하 남았어요.</p>
            <button type="button" class="current-question" data-panel="topic" aria-label="메인 질문과 현재 질문 보기">
                <span class="question-notice-preview"><c:out value="${room.mainQuestion}"/></span>
                <span aria-hidden="true">›</span>
            </button>
            <a class="small" href="<c:out value='${perspectivesUrl}'/>">내 관점 기록</a>
            <template data-content="report">
                <p data-no-reportable hidden>신고할 수 있는 메시지가 아직 없어요.</p>
                <form data-message-report>
                    <label class="form-label" for="report-sequence">신고할 메시지</label>
                    <select class="form-select mb-3" name="sequence" id="report-sequence" required>
                        <option value="">메시지 선택</option>
                    </select>
                    <label class="form-label" for="report-reason">신고 사유</label>
                    <select class="form-select mb-3" name="reason" id="report-reason" required>
                        <option value="">사유 선택</option>
                        <option value="abuse">욕설·비하</option>
                        <option value="privacy">개인정보 노출</option>
                        <option value="other">기타</option>
                    </select>
                    <button type="submit" class="btn btn-dark" value="report">신고 제출</button>
                    <button type="submit" class="btn btn-outline-dark" value="block" formnovalidate>보낸 사람 차단</button>
                    <p class="small mt-2 mb-0">신고에는 사유와 처리 상태가 남아요. 차단하면 지금 방에서 나가고 이후 서로 같은 방에 매칭되지 않아요.</p>
                </form>
            </template>
            <template data-content="topic">
                <div class="topic-card" data-story>
                    <c:if test="${not empty room.category}"><p class="story-category"><c:out value="${room.category}"/></p></c:if>
                    <c:if test="${not empty room.storyTitle}"><h3 class="story-title"><c:out value="${room.storyTitle}"/></h3></c:if>
                    <div class="story-progress" role="progressbar" aria-label="보고 있는 이야기 단계" aria-valuemin="1" aria-valuemax="4" aria-valuenow="1">
                        <c:forEach begin="1" end="4" var="step"><span aria-hidden="true"></span></c:forEach>
                    </div>
                    <section data-story-step="1">
                        <header class="story-step-heading"><span>1/4</span><h4><c:out value="${room.openingTitle}"/></h4></header>
                        <div class="story-scene">
                            <p><c:out value="${room.scenario}"/></p>
                            <p class="story-question"><c:out value="${room.mainQuestion}"/></p>
                        </div>
                    </section>
                    <c:forEach var="question" items="${room.questions}">
                        <section data-story-step="<c:out value='${question.number + 1}'/>" hidden>
                            <header class="story-step-heading"><span><c:out value="${question.number + 1}"/>/4</span><h4><c:out value="${question.title}"/></h4></header>
                            <div class="story-scene">
                                <c:if test="${not empty question.scenario}"><p><c:out value="${question.scenario}"/></p></c:if>
                                <p class="story-question"><c:out value="${question.text}"/></p>
                            </div>
                        </section>
                    </c:forEach>
                    <nav class="story-nav" aria-label="이야기 단계">
                        <button class="btn btn-outline-dark" type="button" data-story-move="-1">이전</button>
                        <button class="btn btn-dark" type="button" data-story-move="1">다음 이야기</button>
                    </nav>
                    <c:if test="${room.step lt 4}">
                        <p class="story-reveal-note small text-body-secondary mt-2">아직 공개되지 않은 이야기는 참여자 전원이 동의하면 열려요.</p>
                    </c:if>
                </div>
            </template>
            <template data-content="people">
                <ul class="list-group list-group-flush">
                    <c:forEach var="person" items="${room.participants}">
                        <li class="list-group-item">
                            <details>
                                <summary><c:out value="${person.nickname}"/></summary>
                                <dl class="participant-profile">
                                    <dt>만 나이대</dt><dd><c:out value="${person.ageGroup}"/></dd>
                                    <dt>어릴 적 성장 지역</dt><dd><c:out value="${person.childhoodRegion}"/></dd>
                                    <dt>생활 단계</dt><dd><c:out value="${person.lifeStage}"/></dd>
                                    <dt>MBTI</dt><dd><c:out value="${person.mbti}"/></dd>
                                    <dt>전공</dt><dd><c:out value="${person.field}"/></dd>
                                </dl>
                            </details>
                        </li>
                    </c:forEach>
                </ul>
            </template>
            <template data-content="question">
                <c:choose>
                    <c:when test="${room.step lt 4}">
                        <p>전원이 동의하면 보조 질문 <c:out value="${room.step}"/>이 공개돼요.</p>
                        <p class="small">동의 <c:out value="${room.questionVotes}"/> / <c:out value="${room.participants.size()}"/>명</p>
                        <button type="button" class="btn btn-dark" data-action="question"
                                data-agree="true" ${room.questionVoted or room.participants.size() lt 2 ? 'disabled' : ''}><c:out value="${room.questionVotes eq 0 ? '공개 요청' : '공개에 동의'}"/></button>
                        <button type="button" class="btn btn-outline-dark" data-action="question"
                                data-agree="false" ${room.questionVotes eq 0 ? 'disabled' : ''}>현재 질문 유지</button>
                    </c:when>
                    <c:otherwise><p>보조 질문 3개가 모두 공개됐어요.</p></c:otherwise>
                </c:choose>
            </template>
            <template data-content="end">
                <p>전원이 동의하면 대화가 종료되고 채팅 기록을 삭제해요.</p>
                <p class="small">동의 <c:out value="${room.endVotes}"/> / <c:out value="${room.participants.size()}"/>명</p>
                <button type="button" class="btn btn-dark" data-action="end"
                        data-agree="true" ${room.endVoted or room.participants.size() lt 2 ? 'disabled' : ''}><c:out value="${room.endVotes eq 0 ? '조기 종료 요청' : '종료에 동의'}"/></button>
                <button type="button" class="btn btn-outline-dark" data-action="end"
                        data-agree="false" ${room.endVotes eq 0 ? 'disabled' : ''}>대화 계속하기</button>
            </template>
            <div id="messages" tabindex="0" aria-label="대화 메시지">
                <c:if test="${empty chatMessages}"><p class="text-body-secondary" data-empty-chat>메시지를 보내 대화를 시작해 보세요.</p></c:if>
                <c:forEach var="message" items="${chatMessages}">
                    <c:choose>
                        <c:when test="${empty message.nickname}">
                            <p class="text-center small text-body-secondary my-3">
                                <c:out value="${message.text}"/>
                                <time class="chat-time ms-1"><c:out value="${message.time}"/></time>
                            </p>
                        </c:when>
                        <c:otherwise>
                            <article class="chat-message ${message.mine ? 'mine' : ''}" data-message-sequence="${message.sequence}">
                                <c:if test="${not message.mine}">
                                    <strong class="chat-nickname"><c:out value="${message.nickname}"/></strong>
                                </c:if>
                                <div class="chat-message-line">
                                    <p class="chat-bubble"><c:out value="${message.text}"/></p>
                                    <time class="chat-time"><c:out value="${message.time}"/></time>
                                </div>
                            </article>
                        </c:otherwise>
                    </c:choose>
                </c:forEach>
            </div>
        </section>
    </c:otherwise>
</c:choose>
