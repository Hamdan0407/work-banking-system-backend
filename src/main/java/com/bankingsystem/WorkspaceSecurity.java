package com.bankingsystem;

import java.util.*;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

interface MfaStatusProvider {String status(Jwt jwt);}
@Service
class LocalMfaStatus implements MfaStatusProvider {
    public String status(Jwt jwt){return "MFA not configured";}
}
@Service
class WorkspaceSecurity {
    final JdbcTemplate db;
    private final MfaStatusProvider mfa;
    WorkspaceSecurity(JdbcTemplate db,MfaStatusProvider mfa){this.db=db;this.mfa=mfa;}
    Map<String,Object> summary(Jwt jwt){return Map.of("mfa",mfa.status(jwt),"emailVerified",Boolean.TRUE.equals(jwt.getClaim("email_verified")),
       "authenticatedAt",jwt.getClaimAsInstant("auth_time"),"device","Device details unavailable");}
    List<Map<String,Object>> events(UUID w,String action,int page){
        return events(w,action,page,false);
    }
    List<Map<String,Object>> events(UUID w,String action,int page,boolean localEmulator){
        if(page<0||page>10000||action!=null&&!action.matches("[A-Z_]{1,60}"))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String sql="""
            select event_type,resource_type,reference,occurred_at,outcome,actor_kind from (
              select id,event_type,resource_type,right(resource_id::text,6) as reference,occurred_at,outcome,actor_kind
              from audit_event where workspace_id=?
              union all
              select e.id,e.event_type,'AUTH_ACCOUNT',null,e.occurred_at,e.outcome,'LOCAL_AUTH_EMULATOR'
              from emulator_auth_event e join customer_workspace w on
                e.target_hash=sha256(convert_to(w.identity_issuer || '/' || w.identity_subject,'UTF8'))
              where w.id=? and ? and upper(w.operating_mode)='SIMULATION'
            ) feed where true
            """;
        return action==null?db.queryForList(sql+" order by occurred_at desc,id limit 20 offset ?",w,w,localEmulator,page*20):
            db.queryForList(sql+" and event_type=? order by occurred_at desc,id limit 20 offset ?",w,w,localEmulator,action,page*20);
    }
    void signal(UUID w,String action){
        if(action==null||!Set.of("LOGOUT_REQUEST","PASSWORD_RESET_REQUEST","EMAIL_VERIFICATION_REQUEST").contains(action))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        db.queryForObject("select record_safe_event(?,?,'SESSION',null,'CLIENT_REPORTED','WORKSPACE_USER')",Object.class,w,action);
    }
}
