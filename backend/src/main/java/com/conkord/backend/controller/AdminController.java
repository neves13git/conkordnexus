package com.conkord.backend.controller;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.conkord.backend.repository.ConversationRepository;
import com.conkord.backend.repository.TokenUsageRepository;
import com.conkord.backend.security.CustomUserDetails;
import com.conkord.backend.service.RateLimitService;

/**
 * Controller para operações administrativas.
 */
@RestController
@RequestMapping("/admin")
public class AdminController {

    private static final Logger logger = LoggerFactory.getLogger(AdminController.class);

    private final TokenUsageRepository tokenUsageRepository;
    private final RateLimitService rateLimitService;
    private final ConversationRepository conversationRepository;

    public AdminController(TokenUsageRepository tokenUsageRepository,
                          RateLimitService rateLimitService,
                          ConversationRepository conversationRepository) {
        this.tokenUsageRepository = tokenUsageRepository;
        this.rateLimitService = rateLimitService;
        this.conversationRepository = conversationRepository;
    }

    /**
     * Verifica se o utilizador autenticado tem role ADMIN.
     */
    @GetMapping("/check")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> checkAdmin(Authentication authentication) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        
        logger.info("Admin check successful for user: {} (UUID: {})", 
                userDetails.getUsername(), userDetails.getUuid());
        
        return ResponseEntity.ok(new AdminCheckResponse(
                true,
                userDetails.getUsername(),
                userDetails.getRole()
        ));
    }

    /**
     * GET /admin/metrics/overview
     * Retorna métricas globais do sistema.
     */
    @GetMapping("/metrics/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SystemOverview> getSystemOverview(@RequestParam(defaultValue = "30") int days) {
        logger.info("Admin requesting system overview for {} days", days);
        
        LocalDateTime since = LocalDateTime.now().minusDays(days);
        
        var usages = tokenUsageRepository.findByCreatedAtAfter(since);
        
        long totalTokens = usages.stream()
                .mapToLong(usage -> usage.getPromptTokens() + usage.getCompletionTokens())
                .sum();
        
        double totalCost = usages.stream()
                .mapToDouble(usage -> usage.getCostEur().doubleValue())
                .sum();
        
        long uniqueUsers = usages.stream()
                .map(usage -> usage.getUserUuid())
                .distinct()
                .count();
        
        long totalRequests = usages.size();
        
        return ResponseEntity.ok(new SystemOverview(
                totalTokens,
                totalCost,
                uniqueUsers,
                totalRequests,
                days
        ));
    }

    /**
     * GET /admin/metrics/users
     * Lista todos os users com suas métricas de consumo.
     */
    @GetMapping("/metrics/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserMetrics>> getUsersMetrics(@RequestParam(defaultValue = "30") int days) {
        logger.info("Admin requesting users metrics for {} days", days);
        
        LocalDateTime since = LocalDateTime.now().minusDays(days);
        var usages = tokenUsageRepository.findByCreatedAtAfter(since);
        
        Map<String, UserMetrics> userMetricsMap = usages.stream()
                .collect(Collectors.groupingBy(
                        usage -> usage.getUserUuid(),
                        Collectors.collectingAndThen(
                                Collectors.toList(),
                                list -> {
                                    long tokens = list.stream()
                                            .mapToLong(u -> u.getPromptTokens() + u.getCompletionTokens())
                                            .sum();
                                    double cost = list.stream()
                                            .mapToDouble(u -> u.getCostEur().doubleValue())
                                            .sum();
                                    return new UserMetrics(
                                            list.get(0).getUserUuid(),
                                            tokens,
                                            cost,
                                            list.size()
                                    );
                                }
                        )
                ));
        
        List<UserMetrics> result = userMetricsMap.values().stream()
                .sorted((a, b) -> Double.compare(b.totalCostEur(), a.totalCostEur()))
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(result);
    }

    /**
     * GET /admin/metrics/user/{userId}
     * Retorna métricas detalhadas de um user específico.
     */
    @GetMapping("/metrics/user/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserDetailedMetrics> getUserDetailedMetrics(@PathVariable String userId) {
        logger.info("Admin requesting detailed metrics for user: {}", userId);
        
        var stats = rateLimitService.getUserUsageStats(userId);
        
        return ResponseEntity.ok(new UserDetailedMetrics(
                userId,
                stats.monthlyTokens(),
                stats.monthlyCostEur(),
                stats.dailyTokens(),
                stats.dailyCostEur(),
                stats.monthlyTokensPercentage(),
                stats.monthlyCostPercentage(),
                stats.dailyTokensPercentage()
        ));
    }

    /**
     * GET /admin/metrics/daily
     * Retorna consumo diário agregado dos últimos N dias.
     */
    @GetMapping("/metrics/daily")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DailyUsage>> getDailyUsage(@RequestParam(defaultValue = "90") int days) {
        logger.info("Admin requesting daily usage for {} days", days);
        
        LocalDateTime since = LocalDateTime.now().minusDays(days);
        var dailyData = tokenUsageRepository.getDailyUsageSince(since);
        
        List<DailyUsage> result = dailyData.stream()
                .map(row -> new DailyUsage(
                        row[0].toString(),  // day
                        ((Number) row[1]).longValue(),  // requests
                        ((Number) row[2]).longValue(),  // tokens
                        ((Number) row[3]).doubleValue()  // cost
                ))
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(result);
    }

    /**
     * DTO para resposta de verificação de admin.
     */
    public record AdminCheckResponse(
            boolean isAdmin,
            String username,
            String role
    ) {}
    
    /**
     * DTO para overview do sistema.
     */
    public record SystemOverview(
            long totalTokens,
            double totalCostEur,
            long uniqueUsers,
            long totalRequests,
            int periodDays
    ) {}
    
    /**
     * DTO para métricas por user.
     */
    public record UserMetrics(
            String userId,
            long totalTokens,
            double totalCostEur,
            long totalRequests
    ) {}
    
    /**
     * DTO para métricas detalhadas de user.
     */
    public record UserDetailedMetrics(
            String userId,
            long monthlyTokens,
            double monthlyCostEur,
            long dailyTokens,
            double dailyCostEur,
            double monthlyTokenPercentage,
            double monthlyCostPercentage,
            double dailyTokenPercentage
    ) {}
    
    /**
     * DTO para consumo diário.
     */
    public record DailyUsage(
            String date,
            long requests,
            long tokens,
            double costEur
    ) {}
    
    /**
     * GET /admin/metrics/summarization
     * Retorna estatísticas sobre a summarization das conversações.
     */
    @GetMapping("/metrics/summarization")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SummarizationStats> getSummarizationStats() {
        logger.info("Admin requesting summarization statistics");
        
        long totalConversations = conversationRepository.count();
        
        // Conversações com sumário criado
        long summarizedCount = conversationRepository.countBySummaryIsNotNull();
        
        // Total de mensagens em conversas sumarizadas
        long messagesInSummarized = conversationRepository.findAll().stream()
                .filter(conv -> conv.getSummary() != null && !conv.getSummary().isEmpty())
                .mapToLong(conv -> conversationRepository.countMessagesByConversation(conv.getId()))
                .sum();
        
        // Percentagem de conversações sumarizadas
        double summarizationRate = totalConversations > 0 
                ? (summarizedCount * 100.0) / totalConversations 
                : 0.0;
        
        return ResponseEntity.ok(new SummarizationStats(
                totalConversations,
                summarizedCount,
                messagesInSummarized,
                summarizationRate
        ));
    }
    
    /**
     * DTO para estatísticas de summarization.
     */
    public record SummarizationStats(
            long totalConversations,
            long summarizedConversations,
            long messagesInSummarized,
            double summarizationRate
    ) {}
}
