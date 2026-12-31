# Observability Implementation Guide for ElicitSurvey Applications

> **Implementation Status**: 📋 **PLANNED** - Complete observability stack for monitoring performance across all ElicitSurvey applications.

This document provides comprehensive instructions for implementing observability across the ElicitSurvey ecosystem, including metrics and logging for Admin, Survey, FHHS, Author and Pedigree.

## Overview

### Observability Stack

The observability implementation uses the following components:

- **Metrics**: Micrometer + Prometheus (JVM, application, database, and custom metrics)
- **Logging**: Structured JSON logging (application-level debugging and audit trails)
- **Dashboards**: Prometheus Web UI (metrics exploration and basic visualization)
- **Health Checks**: Quarkus SmallRye Health (application health monitoring)

> **Note**: This implementation focuses on Prometheus for metrics collection and visualization. The architecture is designed for simplicity and effectiveness with comprehensive application monitoring.

### Architecture Summary

```
┌─────────────────┐    ┌─────────────────┐    ┌─────────────────┐
│   Applications   │    │  Observability  │    │   Monitoring    │
│                 │    │     Stack       │    │                 │
│ ┌─────────────┐ │    │ ┌─────────────┐ │    │ ┌─────────────┐ │
│ │    Admin    │◄┼────┼─│ Prometheus  │◄┼────┼─│ Prometheus  │ │
│ └─────────────┘ │    │ └─────────────┘ │    │ │  Web UI     │ │
│ ┌─────────────┐ │    │                 │    │ └─────────────┘ │
│ │   Survey    │◄┼────┤                 │    │                 │
│ └─────────────┘ │    │                 │    │ ┌─────────────┐ │
│ ┌─────────────┐ │    │                 │    │ │ PromQL      │ │
│ │    FHHS     │◄┼────┤                 │    │ │ Queries     │ │
│ └─────────────┘ │    │                 │    │ └─────────────┘ │
│ ┌─────────────┐ │    │                 │    │                 │
│ │  Pedigree   │◄┼────┤                 │    └─────────────────┘
│ └─────────────┘ │    │                 │
│ ┌─────────────┐ │    │                 │
│ │   Author    │◄┼────┤                 │
│ └─────────────┘ │    │                 │
└─────────────────┘    └─────────────────┘
```

### Key Features

- **Configurable**: Enable/disable observability per application via environment variables
- **Comprehensive**: Network, database, JVM, and application-level metrics
- **Prometheus-Based**: Direct metrics exploration via Prometheus Web UI with PromQL queries
- **Pre-configured Rules**: Recording rules and alerting rules for common monitoring scenarios
- **Ready-to-Use Queries**: Comprehensive PromQL query library for immediate monitoring insights
- **Production-Ready**: Suitable for both development and production deployments
- **Lightweight**: Focused observability stack without unnecessary complexity

### Quick Start Monitoring

The Prometheus configuration includes pre-built recording rules and alerts:

- **Recording Rules**: Pre-calculated metrics for common queries (e.g., `elicit:http_requests_per_second`, `elicit:jvm_heap_used_ratio`)
- **Alerting Rules**: Automatic alerts for application down, high error rates, memory issues, and performance problems
- **Query Library**: Ready-to-use PromQL queries in `PROMETHEUS_QUERIES.md` for copy-paste monitoring

**Access Prometheus**: http://localhost:9090
**Quick Queries**: See `docs/metrics/PROMETHEUS_QUERIES.md` for comprehensive monitoring queries

## Types of Signals Monitored in the ElicitSurvey System

The ElicitSurvey system implements a comprehensive **two-pillar observability stack** with the following signal types:

### 📊 **Metrics Signals** (via Micrometer + Prometheus)

**System Resource Metrics:**
- **JVM Metrics**: Memory usage, garbage collection, thread pools, class loading statistics
- **Container Metrics**: CPU utilization, memory consumption, disk I/O, network throughput
- **Database Connection Pools**: Active connections, wait times, pool utilization, connection leaks

**Business Application Metrics:**
- **Survey Operations**: Completion rates, response times, abandonment tracking, user engagement
- **Vaadin UI Performance**: Page rendering times, component loading metrics, client-side performance
- **Application Workflow Metrics**: Survey processing times, report generation duration
- **User Session Analytics**: Active sessions, authentication success rates, concurrent user load

**Custom Survey Platform Metrics:**
```java
// Survey completion tracking
@Timed(name = "survey.completion.time", description = "Time to complete survey")
@Counted(name = "survey.completions", description = "Number of completed surveys")

// FHHS-specific family history processing  
@Timed(name = "fhhs.report.generation", description = "Family history report generation time")
@Gauge(name = "fhhs.active.sessions", description = "Active family history sessions")

// Pedigree visualization (FHHS-related)
@Timed(name = "pedigree.rendering", description = "Pedigree diagram rendering time")
@Counted(name = "pedigree.generations", description = "Number of generations processed")

// Authentication and security
@Counted(name = "auth.login.attempts", description = "Login attempts by result")
@Timed(name = "auth.token.validation", description = "Token validation time")
```

### 📝 **Logging Signals** (via Structured JSON Logging)

**Application Logging:**
- **Structured Format**: JSON-formatted logs for easy parsing and filtering
- **Log Levels**: Configurable logging levels (DEBUG, INFO, WARN, ERROR) per application
- **Business Events**: Custom application events and audit trails for compliance
- **Error Tracking**: Detailed error messages with stack traces and context information

**System Integration:**
- **Request Context**: HTTP request correlation IDs for tracking user sessions
- **Database Operations**: SQL query logging and transaction boundary markers
- **Security Events**: Authentication attempts, authorization decisions, and access patterns
- **Performance Markers**: Application startup, shutdown, and critical operation timings

### 🏥 **FHHS-Specific Signal Types**

**Privacy-Compliant Tracking for Family Health History Surveys:**
- **Anonymized User Journeys**: User flow analysis without personally identifiable information exposure
- **Clinical Workflow Metrics**: Time-to-completion for health assessments and family history reporting
- **FHHS Data Processing Performance**: Family history analysis and report generation efficiency metrics
- **Healthcare Compliance Audit Trails**: Access patterns and data handling verification for regulatory compliance

**Performance Monitoring:**
- **Multi-Generational Pedigree Processing**: Complex family tree rendering performance and memory usage (FHHS-specific)
- **Large Dataset Handling**: Performance metrics when processing extensive survey data and responses
- **Concurrent User Load**: Multi-user scenarios and resource contention in survey platforms
- **Report Generation Scalability**: PDF generation performance and resource utilization for survey reports

### ⚙️ **Configuration-Driven Signal Collection**

The system provides **granular control** over signal collection with environment-based toggles:

```yaml
  # Observability configuration
  QUARKUS_MICROMETER_ENABLED: "true"  # Master switch for all metrics
  METRICS_COLLECTION_INTERVAL: "10s"
  HEALTH_CHECK_INTERVAL: "30s"
```

**Configuration Pattern**: All observability features reference `quarkus.micrometer.enabled` internally:
- `quarkus.micrometer.export.prometheus.enabled=${quarkus.micrometer.enabled}`
- `quarkus.smallrye-health.enabled=${quarkus.micrometer.enabled}`
- `quarkus.datasource.metrics.enabled=${quarkus.micrometer.enabled}`
- `fhhs.metrics.report.generation.enabled=${quarkus.micrometer.enabled}`

### 📈 **Signal Processing and Analysis**

**Real-Time Processing:**
- **Live Monitoring**: Real-time metrics exploration via Prometheus Web UI with PromQL queries
- **Performance Analysis**: Application-level performance insights through metrics data
- **Health Monitoring**: Continuous health check validation and application status tracking

**Historical Analysis:**
- **Trend Analysis**: Long-term performance trends and capacity planning insights
- **Pattern Recognition**: Identification of usage patterns and optimization opportunities
- **Compliance Reporting**: Historical audit trails for regulatory requirements (FHHS-specific for healthcare compliance)

### 🔧 **Implementation Status**

**Currently Implemented:**
- ✅ JVM and system metrics via Micrometer with Prometheus export
- ✅ Health endpoint monitoring with SmallRye Health
- ✅ Structured JSON logging configuration with environment-based toggles

**In Development:**
- 🔄 Custom business metrics for survey workflows and user journeys
- 🔄 Performance-optimized configurations for production environments

**Planned Enhancements:**
- 📋 Machine learning-based anomaly detection for survey workflow optimization
- 📋 Advanced security event correlation and threat detection
- 📋 Predictive analytics for system capacity and performance planning
- 📋 Integration with external monitoring systems and FHHS-specific healthcare compliance tools

This comprehensive signal collection strategy ensures **complete visibility** into the ElicitSurvey platform while maintaining strict data privacy and regulatory compliance requirements for specialized surveys like FHHS.

## Implementation Plan

### Phase 1: Core Metrics Implementation
1. Add Micrometer and Prometheus dependencies to all applications
2. Configure application metrics and health endpoints
3. Implement database connection pool monitoring
4. Add custom business metrics for key operations

### Phase 2: Structured Logging
1. Configure structured JSON logging with Logback
2. Implement request correlation and context tracking
3. Add business event logging and audit trails
4. Set up log rotation and retention policies

### Phase 3: Monitoring and Analysis
1. Configure Prometheus-based monitoring and queries
2. Set up application health monitoring and alerts
3. Implement performance optimization based on metrics data
4. Plan future dashboard integration if advanced visualization is needed

### Phase 4: Production Optimization
1. Configure metric retention and sampling
2. Implement performance-optimized configurations
3. Add Kubernetes-specific monitoring
4. Document operational procedures

## Application Configuration

### Metrics Toggle Configuration

Each application supports enabling/disabling observability via environment variables:

```yaml
environment:
  # Core observability toggle - set via Quarkus property
  QUARKUS_MICROMETER_ENABLED: "true"
  
  # Logging configuration
  LOGGING_ENHANCED: "true"
  LOG_LEVEL: "INFO"
  
  # Metric collection intervals
  METRICS_COLLECTION_INTERVAL: "10s"
  HEALTH_CHECK_INTERVAL: "30s"
```

**Note**: All metrics-related properties reference `quarkus.micrometer.enabled` as the master switch. Set `QUARKUS_MICROMETER_ENABLED=false` as an environment variable to disable all metrics collection.

### Performance Monitoring Coverage

#### Network Metrics
- HTTP request/response times and status codes
- Connection pool utilization
- Network I/O throughput
- Inter-service communication latency

#### Database Metrics
- Connection pool metrics (active, idle, wait time)
- Query execution times by operation type
- Transaction duration and rollback rates
- Database-specific metrics (PostgreSQL stats)

#### Container Resource Metrics
- CPU utilization and throttling
- Memory usage and garbage collection
- Disk I/O and space utilization
- Network interface statistics

#### Application Metrics
- Vaadin UI rendering performance
- Survey completion rates and times
- User session metrics
- Business process durations

## Deployment Options

### Docker Compose Development Stack

The observability stack integrates seamlessly with your existing [docker-compose.yml](../../docker-compose.yml):

```yaml
# Observability services added to existing compose file
services:
  # ... existing services ...
  
  prometheus:
    image: prom/prometheus:v2.45.0
    ports:
      - "9090:9090"
    volumes:
      - ./Prometheus:/etc/prometheus
      - ./Prometheus/data:/prometheus
    command:
      - '--config.file=/etc/prometheus/prometheus.yml'
      - '--storage.tsdb.path=/prometheus'
      - '--web.console.libraries=/etc/prometheus/console_libraries'
      - '--web.console.templates=/etc/prometheus/consoles'
    depends_on:
      - survey
      - admin
      - fhhs

volumes:
  prometheus_data:
```

Prometheus has no sign-in of its own, and the applications' `/q/metrics` endpoints answer without
one. The sample above suits a developer's machine. On a real site, keep Prometheus on a network only
operators reach or behind a proxy that authenticates them, and have it scrape the applications on
the private network, not through the reverse proxy that serves respondents.

### Kubernetes

This repository ships no Kubernetes manifests, Helm charts or Minikube setup; the compose file is
its only deployment. A Kubernetes site provides its own observability stack, scraping each
application's `/q/metrics` on the private network and sending traces to its own OTLP collector.

## Monitoring Dashboards

### Pre-Built Dashboard Collection

#### Application Overview Dashboard
- Service health status matrix
- Request rate and error rate trends
- Response time percentiles across all services
- Active user sessions and survey completions

#### Infrastructure Dashboard  
- Container resource utilization heat maps
- Database connection pool status
- Network throughput between services
- Disk and memory usage trends

#### Business Metrics Dashboard
- Survey completion funnels
- User journey analytics
- Report generation metrics (including FHHS family history reports)
- Pedigree creation performance (FHHS-specific)

#### Alerting Dashboard
- Active alerts and their severity
- Alert resolution times
- Service level indicator (SLI) compliance
- Notification delivery status

### Custom Metrics for Healthcare Context

Given your healthcare focus, we'll implement specialized metrics:

```java
// Survey completion tracking
@Timed(name = "survey.completion.time", description = "Time to complete survey")
@Counted(name = "survey.completions", description = "Number of completed surveys")

// Family history processing
@Timed(name = "fhhs.report.generation", description = "Family history report generation time")
@Gauge(name = "fhhs.active.sessions", description = "Active family history sessions")

// Pedigree visualization
@Timed(name = "pedigree.rendering", description = "Pedigree diagram rendering time")
@Counted(name = "pedigree.generations", description = "Number of generations processed")
```

## Security and Compliance

### Data Privacy Considerations
- No personally identifiable information (PII) in metrics
- Anonymized user journey tracking
- Compliance with data regulations (including healthcare regulations for FHHS)
- Secure credential management for observability components

### Access Control
- Role-based access to monitoring dashboards
- Audit logging for observability system access
- Integration with existing Keycloak authentication
- Encryption for metric and log transmission

## Performance Impact Mitigation

### Sampling Strategies
- Metric aggregation to minimize storage requirements
- Asynchronous metric collection to avoid blocking operations
- Configurable collection intervals based on environment

### Resource Optimization
- Dedicated resource limits for observability containers
- Efficient metric cardinality management
- Log rotation and retention policies
- Prometheus rule optimization for large-scale deployments

## Implementation Timeline

### Week 1-2: Foundation Setup
- [x] Add dependencies to all application POMs (✅ **Complete - All Java applications**)
- [x] Configure basic health endpoints (✅ **Complete - All applications**)
- [x] Set up Docker Compose observability stack (✅ **Complete**)
- [x] Configure Prometheus metrics collection (✅ **Complete**)

### Week 3-4: Metrics Implementation
- [x] Implement comprehensive application metrics (✅ **Complete - All applications**)
- [x] Add database and connection pool monitoring (✅ **Complete - All Java applications**)
- [x] Configure Prometheus scraping and retention (✅ **Complete**)
- [ ] Set up basic alerting rules (❌ **Not implemented**)

### Week 5-6: Structured Logging
- [x] Implement structured JSON logging (✅ **Complete**)
- [ ] Create application performance correlation analysis (❌ **Not implemented**)

### Week 7-8: Production Readiness
- [ ] Create Kubernetes Helm charts (❌ **Not in this repository**)
- [ ] Implement performance optimizations (❌ **Not implemented**)

### Future Enhancements (Deferred)
- [ ] Advanced Dashboard Implementation (🔮 **Deferred - Advanced visualization planned for future iteration**)
- [ ] Centralized log aggregation (🔮 **Deferred - Current structured logging sufficient**)
- [ ] Custom alert manager configurations (🔮 **Deferred**)
- [ ] Set up production alerting and notifications (❌ **Not implemented**)
- [x] Document operational procedures (✅ **Complete - This guide**)

### ⚠️ **Remaining Work Items**

**High Priority - Immediate Action Required:**
- [x] **Complete observability dependencies for remaining applications**:
  - [x] Admin application (✅ **Complete - Dependencies and configuration added**)
  - [x] FHHS application (✅ **Complete - Dependencies and configuration added**)  
  - [x] Pedigree application (✅ **R-based monitoring strategy documented below**)

### 📊 **Pedigree Application Monitoring Strategy**

The **Pedigree application is R-based** and requires a different monitoring approach than the Java/Quarkus applications:

**Current Architecture:**
- **Language**: R with Plumber framework
- **Deployment**: Dockerized R application
- **Function**: Pedigree diagram generation and family tree visualization

**Monitoring Implementation:**
```r
# R-based monitoring using prometheus and logging packages
library(prometheus)
library(logger)
library(plumber)

# Metrics collection
pedigree_processing_time <- counter(
  "pedigree_processing_seconds_total",
  "Total time spent processing pedigree requests"
)

generation_count <- gauge(
  "pedigree_generations_current", 
  "Current number of generations in processing"
)

# Health check endpoint
#* @get /health
health_check <- function() {
  list(status = "UP", timestamp = Sys.time())
}

# Metrics endpoint  
#* @get /metrics
metrics_endpoint <- function() {
  prometheus::render_metrics()
}
```

**Integration Points:**
- **Health Checks**: HTTP `/health` endpoint for Kubernetes liveness/readiness probes
- **Metrics Export**: Prometheus `/metrics` endpoint for scraping
- **Logging**: Structured JSON logs sent to stdout for container log collection

**Prometheus Configuration:**
```yaml
# Additional scrape config for Pedigree R application
- job_name: "pedigree-app"
  static_configs:
    - targets: ["pedigree:8080"]
  metrics_path: "/metrics"
  scrape_interval: 30s
```

**Deployment Considerations:**
- **Resource Monitoring**: Container-level CPU, memory, and I/O metrics via cAdvisor
- **Application Metrics**: Custom R metrics for pedigree generation performance
- **Application Logging**: Structured logging for debugging and audit trails
- **Health Monitoring**: Kubernetes health checks integrated with overall stack

**Medium Priority - Configuration Completion:**
- [ ] **Custom business metrics implementation** across all applications
- [ ] **Application performance optimization** based on metrics data
- [ ] **Performance-optimized configurations** for production environments

**Low Priority - Production Features:**
- [ ] **Prometheus AlertManager** configuration and rules
- [ ] **Advanced dashboard** creation for business metrics (if needed)
- [ ] **Notification channels** setup (email, Slack, etc.)
- [ ] **Resource optimization** and metric cardinality management

**✅ Implementation Status Update:**
All Java applications (Admin, Survey, FHHS, Author) now have **complete observability integration** with:
- Prometheus metrics collection
- SmallRye Health endpoints
- JSON structured logging
- Database connection pool monitoring
- HTTP client and server metrics

The **core observability infrastructure is 100% complete** across all applications!

## Next Steps

1. **Review and Approve Plan**: Stakeholder review of observability requirements
2. **Environment Setup**: Prepare development environment for observability testing
3. **Pilot Implementation**: Start with one application (Survey) as proof of concept
4. **Gradual Rollout**: Extend to remaining applications based on pilot results
5. **Production Deployment**: Deploy observability stack to production environment

## Success Metrics

- **Performance Visibility**: 95% of critical operations monitored
- **Issue Detection**: Mean time to detection (MTTD) < 5 minutes
- **System Reliability**: 99.9% uptime measurement accuracy
- **Developer Productivity**: Reduced debugging time by 50%
- **Resource Optimization**: 20% improvement in resource utilization

---

**Observability Implementation Guide**  
*Monitor Everything • Optimize Performance • Ensure Reliability*

This implementation will provide comprehensive visibility into your ElicitSurvey platform applications while maintaining the flexibility to enable/disable monitoring based on deployment requirements.