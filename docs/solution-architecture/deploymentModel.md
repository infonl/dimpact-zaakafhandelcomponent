# ZAC deployment model

The ZAC deployment model is illustrated in the deployment diagram below. 
Dependencies to external services are not shown here, but are described in the [ZAC system context](systemContext.md).

```mermaid
graph TB
    subgraph "Deployment Scripts"
        HELM[ZAC Helm Chart<br/>Manages Pods & CronJobs]
    end
    
    subgraph "Kubernetes Cluster"
        subgraph "ZAC Application Pods"
            ZAC[ZAC Application<br/>Docker Container]
            SOLR[Apache Solr<br/>Search Engine]
            OPA[OPA<br/>Open Policy Agent]
            OFFICE[Gotenberg<br/>Document Conversion]
        end
        
        subgraph "Cron Jobs"
            SIGNAL[Send Signaleringen<br/>CronJob<br/>Daily]
            DELETE[Delete Old Signaleringen<br/>CronJob<br/>Daily]
        end
    
        subgraph "ZGW APIs"
            ZRC[Zaken API<br/>ZRC]
            ZTC[Catalogi API<br/>ZTC]
            DRC[Documenten API<br/>DRC]
        end

        subgraph "Notification Services"
            NOTIF[Open Notificaties<br/>Notification API]
        end

        subgraph "Authentication"
            KEYCLOAK[Keycloak<br/>Identity Provider]
        end
        
        subgraph "Database"
            POSTGRES[(PostgreSQL<br/>Database<br/>Not managed by Helm)]
        end
    end
    
    %% Connections
    HELM -.-> ZAC
    HELM -.-> SIGNAL
    HELM -.-> DELETE
    HELM -.-> SOLR
    HELM -.-> OPA
    HELM -.-> OFFICE
    
    ZAC --> POSTGRES
    ZAC --> ZRC
    ZAC --> ZTC
    ZAC --> DRC
    ZAC --> NOTIF
    ZAC --> KEYCLOAK
    ZAC --> SOLR
    ZAC --> OPA
    
    SIGNAL --> ZAC
    DELETE --> ZAC
    
    %% Styling
    classDef zacComponent fill:#e1f5fe
    classDef external fill:#fff3e0
    classDef database fill:#e8f5e8
    classDef cronJob fill:#f3e5f5
    classDef helm fill:#fff8e1
    classDef users fill:#fce4ec
    
    class ZAC,SOLR,OPA,OFFICE zacComponent
    class POSTGRES database
    class SIGNAL,DELETE cronJob
    class HELM helm
    class ZRC,ZTC,DRC,NOTIF,KEYCLOAK external
```

ZAC consists of [a number of components](systemContext.md) that are packaged as Docker images and together make up the full ZAC application.
These components are deployed as Kubernetes pods using the [ZAC Helm Chart](../../charts/zac).

Besides these pods ZAC also uses the following Kubernetes cron jobs, which are also deployed using the ZAC Helm Chart:

| Cron job name | Description                                                                                                                                                                                                 | Frequency |
|---------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------|
| Send signaleringen | Calls the ZAC 'send signaleringen' endpoint, so that ZAC will send out 'signaleringen' for zaken that have almost reached their due date (e.g. “Graag actie, op DD-MM-YYYY moet zaak ZAAK-XXX afgehandeld zijn”). | Daily |
| Delete old signaleringen | Calls the ZAC 'delete old signaleringen' endpoint, so that ZAC will delete any 'signaleringen' that are older than a certain configured amount of days.                                                     | Daily |

## Dependencies

ZAC requires an existing PostgreSQL database to store its data.
This database is not provisioned by the ZAC Helm Chart and must be created separately before deploying ZAC.

Also, ZAC has a number of external dependencies that are not part of the ZAC Helm Chart and must be provided separately.
The connection configuration for these dependencies must be provided to the ZAC Helm chart during deployment.
Please see the [ZAC system context](systemContext.md) for an overview of these dependencies.

## Cloud-agnostic deployment

ZAC is cloud-agnostic and can be deployed on any Kubernetes cluster, regardless of the cloud provider or on-premises setup.

## Scalability

ZAC currently cannot scale horizontally. This means that there can only be one instance of ZAC running on any given environment.

Should the need arise for horizontal scalability for ZAC in the future, some things that will need to be tackled to achieve this include:
- Realtime screen events and the attribution of notification echoes to the user who made the change, which work per
  instance. Received notifications are already handled once among instances: ZAC stores them in its database and an
  instance claims a notification with a lease before it handles it
  ([ADR 0031](decisions/0031-store-a-received-notification-before-handling-it-and-retry-each-handler-on-its-own.md)).
- Session management. ZAC uses HTTP sessions to keep track of logged-in users.
  Either sticky sessions will need to be used at the load balancer level, or session data will need to be stored in a shared session store (e.g. Redis).
- Locking.
  ZAC uses in-memory locks to prevent race conditions when updating certain data from ZAC in the ZGW register (like Open Zaak).
  This applies, for example, when a zaak is assigned an employee (a zaak can only be assigned to one employee at a time).
