from html import unescape
from urllib.request import build_opener, HTTPCookieProcessor, HTTPRedirectHandler, Request
from urllib.parse import urlencode
from urllib.error import HTTPError
from http.cookiejar import CookieJar
import base64
import json
import os
import re
import socket
import time
import uuid

# Runs against an isolated, empty test database with the manual topic seed loaded.
# Never point this integration test at a production deployment.
base = 'http://127.0.0.1:18784/seecha'
suffix=uuid.uuid4().hex[:6]
class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self,*args): return None
class Client:
    def __init__(self):
        self.jar=CookieJar()
        self.opener=build_opener(HTTPCookieProcessor(self.jar),NoRedirect())
    def request(self, route, data=None):
        req=Request(base+route,data=None if data is None else urlencode(data).encode())
        try: response=self.opener.open(req,timeout=5)
        except HTTPError as e: response=e
        with response: return response.code,response.read().decode()
    def register(self,index):
        status,html=self.request('/auth/register')
        assert status==200
        fields={}
        for name,options in re.findall(r'<select[^>]* name="([^"]+)"[^>]*>(.*?)</select>',html,re.S):
            fields[name]=next(v for v in re.findall(r'<option value="([^"]*)"',options) if v)
        status,body=self.request('/auth/register',{**fields,'token':attr(html,'name="token" value'),'username':f'smoke{suffix}{index}', 'nickname':f'시험{suffix}{index}', 'password':'LocalOnly123!', 'adult':'yes','privacyConsent':'yes'})
        assert status==303,(status,body[:150])
        status,html=self.request('/match')
        assert status==200
        self.token=attr(html,'data-token')
    def match(self,action,**params):
        status,body=self.request('/api/match/'+action,{'token':self.token,**params})
        assert status==200,(status,body[:150])
        return json.loads(body)
    def room(self):
        status,body=self.request('/room')
        assert status==200,(status,body[:150])
        return body
    def ws(self):
        s=socket.create_connection(('127.0.0.1',18784),5)
        key=base64.b64encode(os.urandom(16)).decode()
        cookie='; '.join(f'{c.name}={c.value}' for c in self.jar)
        request=('GET /seecha/api/room/socket HTTP/1.1\r\nHost: 127.0.0.1:18784\r\n'
                 'Upgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\n'
                 'Origin: http://127.0.0.1:18784\r\n'
                 f'Sec-WebSocket-Key: {key}\r\nCookie: {cookie}\r\n\r\n')
        s.sendall(request.encode())
        f=s.makefile('rb')
        status=f.readline()
        assert b'101' in status,status
        while f.readline() not in (b'\r\n',b''): pass
        return s,f
def attr(html, name):
    return re.search(name + r'="([^"]+)"', html)[1]
def send(s,body):
    message=json.dumps(body).encode()
    assert len(message)<126
    mask=os.urandom(4)
    s.sendall(bytes([129,128+len(message)])+mask+bytes(value^mask[i%4] for i,value in enumerate(message)))
def frame(f):
    header=f.read(2)
    assert header and header[0]==129,header
    size = header[1]
    if size == 126: size = int.from_bytes(f.read(2), "big")
    if size == 127: size = int.from_bytes(f.read(8), "big")
    return f.read(size).decode()
def wait_frame(f,wanted):
    for _ in range(5):
        if frame(f)==wanted: return
    raise AssertionError(wanted)
clients=[Client() for _ in range(7)]
for i,c in enumerate(clients): c.register(i)
assert Client().request('/api/room/view')[0]==401
assert clients[0].request('/admin')[0]==403
for c in clients[:4]: state=c.match('join')
for c in clients[:4]: c.match('ready',ready='true',revision=state['revision'])
a,b,*_=clients
a_room=a.room()
key=attr(a_room,'data-room-key')
sa,fa=a.ws()
sb,fb=b.ws()
for message in ('hello', 'another hello'):
    send(sa,{'roomKey':key,'requestId':(request_id:=str(uuid.uuid4())),'message':message})
    wait_frame(fa,'ack:'+request_id+':204')
    frame_data=json.loads(frame(fb))
    assert frame_data['type']=='messages' and frame_data['messages'][0]['text']==message
    time.sleep(.8)
assert '<template data-content="report">' in b.room()
assert '신고할 메시지' in unescape(b.room())
assert '신고하기' in b.room()
send(sa, {'roomKey': key, 'requestId': (blocked_id := str(uuid.uuid4())), 'message': '시발'})
wait_frame(fa, 'ack:' + blocked_id + ':422')
assert '시발' not in unescape(b.room())
for profanity in ('시발이라고', 'ㅅㅂㅅㅂ', '씨1발'):
    assert a.request('/api/room/send', {'token': a.token, 'roomKey': key,
            'requestId': str(uuid.uuid4()), 'message': profanity})[0] == 422
c=clients[4]
assert c.match('join')['count']==1
c.match('cancel')
assert clients[3].request('/room/leave', {'token': clients[3].token})[0] == 303
assert c.match('join')['count']==4
active = [*clients[:3], c]
assert 'another hello' not in c.room()
for d in clients[5:]: state=d.match('join')
for d in clients[5:]: d.match('ready',ready='true',revision=state['revision'])
assert 'another hello' not in clients[5].room()
sa.close();fa.close()
sa,fa=a.ws()
assert 'another hello' in a.room()
seq=re.findall(r'data-message-sequence="(\d+)"',b.room())[-1]
assert b.request('/api/room/report',{'token':b.token,'roomKey':key,'sequence':seq,'reason':'other'})[0]==204
assert b.request('/api/room/report',{'token':b.token,'roomKey':key,'sequence':seq,'reason':'other'})[0]==204
room=a.room()
conv=re.search(r'conversation=([0-9a-f-]{36})',room)[1]
path='/perspectives?conversation='+conv
status,html=a.request(path)
assert status==200,(status,html[:150])
assert '채팅방으로 돌아가기' in html
p_token=attr(html,'name="token" value')
params={'conversation':conv,'step':'1','token':p_token}
assert a.request('/perspectives',{**params,'action':'save','note':'private test note'})[0]==303
assert 'private test note' in a.request(path)[1]
assert 'private test note' not in b.request(path)[1]
assert clients[5].request(path)[0]==404
assert a.request('/perspectives',{**params,'action':'save','note':'private edited note'})[0]==303
assert 'private edited note' in a.request(path)[1]
assert a.request('/perspectives',{**params,'action':'delete'})[0]==303
assert 'private edited note' not in a.request(path)[1]
assert a.request('/perspectives',{**params,'action':'save','note':'first reflection'})[0]==303
for step in range(2, 5):
    rev=attr(a.room(),'data-revision')
    for c in active:
        assert c.request('/api/room/question',{'token':c.token,'revision':rev,'agree':'true'})[0]==204
    assert f'data-step="{step}"' in a.room()
    time.sleep(1.05)
assert a.request('/perspectives',{**params,'step':'4','action':'save','note':'last reflection'})[0]==303
rev=attr(a.room(),'data-revision')
for c in active:
    assert c.request('/api/room/end',{'token':c.token,'revision':rev,'agree':'true'})[0]==204
status, comparison=a.request(path)
assert status==200 and '첫 단계' in comparison and '마지막 단계' in comparison
assert 'first reflection' in comparison and 'last reflection' in comparison
assert conv in a.request('/perspectives')[1]
assert a.request('/api/room/view')[1].find('another hello') == -1
assert Client().request('/auth/find-id')[0] == 404
for participant in clients[5:]:
    assert participant.request('/room/leave', {'token': participant.token})[0] == 303
for participant in (a, b):
    state = participant.match('join')
for participant in (a, b):
    participant.match('ready', ready='true', revision=state['revision'])
time.sleep(1)
key = attr(a.room(), 'data-room-key')
assert a.request('/api/room/send', {'token': a.token, 'roomKey': key,
        'requestId': str(uuid.uuid4()), 'message': 'block test message'})[0] == 204
sequence = re.findall(r'data-message-sequence="(\d+)"', b.room())[-1]
assert b.request('/api/room/report', {'token': b.token, 'roomKey': key,
        'sequence': sequence, 'operation': 'block'})[0] == 204
assert b.match('join')['count'] == 1
closed = a.room()
assert '참여자가 한 명만 남아 대화가 종료됐어요.' in closed
assert 'block test message' not in closed
assert json.loads(a.request('/api/match/status')[1])['state'] == 'idle'
assert a.match('join')['count'] == 1
print('PASS: four participants, ordered WebSocket messages, reconnect, separate rooms, late join privacy, four stages, notes CRUD/ownership/comparison, report and non-admin denial')
