-- V39: BSF BIR 端点转 SCRIPT 模式（2026-12-24 BSF 真流量冒烟实弹修正）
-- 根因：MatchUtils.matchesMap 对 XML 字符串 body 恒 false（actual 非 Map 即 false）——
-- V38/V15 的 BIR 条件场景（gbaUAware/btid-error）从未真正命中，全部落默认场景。
-- SCRIPT 模式在脚本内做字符串判别，三态（GBA_ME/GBA_U/btid-error Fault）真实生效。
-- 旧 BIR 场景行（4 条）随之退役；getAuthorizationHeader 场景（default {}）不受影响。
set local lock_timeout = '5s';

DELETE FROM template_scenes
WHERE template_endpoint_id IN (
  SELECT e.id FROM template_endpoints e JOIN templates t ON t.id = e.template_id
  WHERE t.scope = 'SYSTEM' AND t.name = 'BSF GBA 引导' AND e.name = 'BIR Bootstrapping Info Request');

UPDATE template_endpoints e
SET response_mode = 'SCRIPT',
    script_language = 'javascript',
    script_content = 'var body = String(request.body || '''');
var xmlHead = ''<?xml version="1.0" encoding="UTF-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>'';
var xmlTail = ''</soap:Body></soap:Envelope>'';
function biaXml(gbaType, extraKey, extraVal, uid) {
  var extra = extraKey ? (''<'' + extraKey + ''>'' + extraVal + ''</'' + extraKey + ''>'') : '''';
  return xmlHead
    + ''<typens:requestBootstrappingInfoResponse xmlns:typens="urn:3gpp:gba:GBAService:2010-02">''
    + ''<impu>tel:+8613800138000</impu>''
    + ''<impi>123456789012345@naf.mnc000.mcc460.pub.3gppnetwork.org</impi>''
    + ''<meKeyMaterial>YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=</meKeyMaterial>'' + extra
    + ''<keyExpiryTime>2027-12-31T23:59:59Z</keyExpiryTime>''
    + ''<bootstrappingInfoCreationTime>2026-01-01T00:00:00Z</bootstrappingInfoCreationTime>''
    + ''<gbaType>'' + gbaType + ''</gbaType>''
    + ''<ussList><uss><id>1</id><type>0</type><nafGroup>default</nafGroup><uids><uid>'' + uid + ''</uid></uids><flags><flag>0</flag></flags></uss></ussList>''
    + ''</typens:requestBootstrappingInfoResponse>'' + xmlTail;
}
if (body.indexOf(''btid-error'') >= 0) {
  response = { status_code: 500, headers: { ''Content-Type'': ''application/soap+xml;charset=utf-8'' }, body: xmlHead + ''<soap:Fault><faultcode>soap:Server</faultcode><faultstring>Bootstrapping info not found for btid=btid-error</faultstring></soap:Fault>'' + xmlTail };
} else if (body.indexOf(''<gbaUAware>true</gbaUAware>'') >= 0 || body.indexOf(''gbaUAware="true"'') >= 0) {
  response = { status_code: 200, headers: { ''Content-Type'': ''application/soap+xml;charset=utf-8'' }, body: biaXml(''GBA_U'', ''uiccKeyMaterial'', ''asdMZXRleWFtcGxlMTIzNDU2Nzg5MGFiY2RlZmdoaQ=='', ''tel:+8613800138000'') };
} else {
  response = { status_code: 200, headers: { ''Content-Type'': ''application/soap+xml;charset=utf-8'' }, body: biaXml(''GBA_ME'', null, null, ''tel:+8613800138000'') };
}
',
    updated_at = localtimestamp
WHERE e.template_id IN (SELECT id FROM templates WHERE scope = 'SYSTEM' AND name = 'BSF GBA 引导')
  AND e.name = 'BIR Bootstrapping Info Request';
