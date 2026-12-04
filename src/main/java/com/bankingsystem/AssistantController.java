package com.bankingsystem;

import java.util.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/guidance")
class AssistantController {
    private final WorkspaceService workspaces;
    private final AssistantService assistant;
    private final FindingRules findings;
    private final WorkspaceSecurity security;
    AssistantController(WorkspaceService w,AssistantService a,FindingRules f,WorkspaceSecurity s){workspaces=w;assistant=a;findings=f;security=s;}
    private UUID owner(Jwt jwt){
        Workspace workspace=workspaces.owned(jwt);
        if("PRODUCTION".equalsIgnoreCase(workspace.mode))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return workspace.id;
    }
    record Query(String question){}
    record Review(String status){}
    record Signal(String action){}
    @PostMapping("/assistant") Object answer(@AuthenticationPrincipal Jwt jwt,@RequestBody Query body){return assistant.ask(owner(jwt),body.question());}
    @GetMapping("/insights") Object insights(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") int page){return findings.list(owner(jwt),"INSIGHT",page);}
    @GetMapping("/risks") Object risks(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") int page){return findings.list(owner(jwt),"RISK",page);}
    @PostMapping("/insights/{id}/dismiss") Object dismiss(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){return findings.review(owner(jwt),id,"INSIGHT","DISMISSED");}
    @PostMapping("/risks/{id}/review") Object review(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestBody Review body){return findings.review(owner(jwt),id,"RISK",body.status());}
    @GetMapping("/security") Object security(@AuthenticationPrincipal Jwt jwt){owner(jwt);return security.summary(jwt);}
    @GetMapping("/events") Object events(@AuthenticationPrincipal Jwt jwt,@RequestParam(required=false) String action,@RequestParam(defaultValue="0") int page){return security.events(owner(jwt),action,page,"EMULATOR".equals(jwt.getHeaders().get("alg")));}
    @PostMapping("/session-events") Object signal(@AuthenticationPrincipal Jwt jwt,@RequestBody Signal body){security.signal(owner(jwt),body.action());return Map.of("recorded",true);}
}
