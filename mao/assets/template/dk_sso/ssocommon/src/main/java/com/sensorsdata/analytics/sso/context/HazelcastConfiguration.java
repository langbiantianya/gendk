package com.sensorsdata.analytics.sso.context;

import com.hazelcast.config.Config;
import com.hazelcast.config.EvictionConfig;
import com.hazelcast.config.EvictionPolicy;
import com.hazelcast.config.IcmpFailureDetectorConfig;
import com.hazelcast.config.InMemoryFormat;
import com.hazelcast.config.InterfacesConfig;
import com.hazelcast.config.JoinConfig;
import com.hazelcast.config.MapConfig;
import com.hazelcast.config.MaxSizePolicy;
import com.hazelcast.config.MulticastConfig;
import com.hazelcast.config.NearCacheConfig;
import com.hazelcast.config.NetworkConfig;
import com.hazelcast.config.SocketInterceptorConfig;
import com.hazelcast.config.TcpIpConfig;
import com.sensorsdata.analytics.sso.config.JobConfig;
import com.sensorsdata.analytics.sso.utils.Constants;
import com.sensorsdata.armada.hyperionclient.HyperionClientFactory;
import com.sensorsdata.armada.hyperionclient.client.DeployTopo;
import com.sensorsdata.armada.hyperionclient.client.InnerServiceTopology;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;

@Slf4j
@Import(value={JobConfig.class})
@Configuration
public class HazelcastConfiguration {

    @Bean
    @Lazy
    public Config hazelCastConfig(JobConfig jobConfig) {
        TcpIpConfig tcpIpConfig = new TcpIpConfig().setEnabled(true).setConnectionTimeoutSeconds(20);
        List<String> members = this.getMembers(jobConfig);
        log.info("members is {}", members);
        tcpIpConfig.setMembers(members);
        MulticastConfig multicastConfig = new MulticastConfig().setEnabled(false);
        JoinConfig joinConfig = new JoinConfig().setMulticastConfig(multicastConfig).setTcpIpConfig(tcpIpConfig);
        ArrayList<Integer> list = new ArrayList<Integer>();
        list.add(0);
        NetworkConfig networkConfig = new NetworkConfig().setJoin(joinConfig).setPortAutoIncrement(true).setPort(jobConfig.getHazelcastPort()).setOutboundPorts(list).setInterfaces(new InterfacesConfig().setEnabled(false)).setSocketInterceptorConfig(new SocketInterceptorConfig().setEnabled(false)).setIcmpFailureDetectorConfig(new IcmpFailureDetectorConfig().setEnabled(false));
        NearCacheConfig nearCacheConfig = new NearCacheConfig().setName("default").setInMemoryFormat("BINARY").setTimeToLiveSeconds(60).setMaxIdleSeconds(60).setCacheLocalEntries(false);
        EvictionConfig evictionConfig = new EvictionConfig().setMaxSizePolicy(MaxSizePolicy.ENTRY_COUNT).setSize(500).setEvictionPolicy(EvictionPolicy.LRU);
        MapConfig mapConfig = new MapConfig().setName("mapConfig").setNearCacheConfig(nearCacheConfig).setBackupCount(0).setInMemoryFormat(InMemoryFormat.BINARY).setEvictionConfig(evictionConfig);
        HashMap<String, MapConfig> maps = new HashMap<String, MapConfig>();
        maps.put("mapConfig", mapConfig);
        return new Config().setNetworkConfig(networkConfig).setMapConfigs(maps).setClusterName("dk-sso");
    }

    public List<String> getMembers(JobConfig jobConfig) {
        ArrayList<String> members = new ArrayList<String>();
        if (!jobConfig.isHighAvailability()) {
            members.add("127.0.0.1");
        } else {
            if (jobConfig.getHostList() != null) {
                return jobConfig.getHostList();
            }
            boolean isInLocal = false;
            try (InnerServiceTopology innerServiceTopology = HyperionClientFactory.newInnerServiceTopology();){
                List<String> serviceHostListByRole = innerServiceTopology.getServiceHostListByRole(jobConfig.getProduct(), jobConfig.getModule(), jobConfig.getRole());
                if (serviceHostListByRole.size() <= 1) {
                    try (DeployTopo deployTopo = HyperionClientFactory.newDeployTopo();){
                        log.warn("number of surviving nodes [{}] < 1", (Object)serviceHostListByRole.size());
                        serviceHostListByRole = deployTopo.getAllHostNameList();
                        log.info("all host name size is {}", (Object)serviceHostListByRole.size());
                    }
                }
                for (String host : serviceHostListByRole) {
                    String hostName = host.split(":")[0];
                    members.add(hostName);
                    if (!Constants.IP.equals(hostName)) continue;
                    isInLocal = true;
                }
                if (!isInLocal) {
                    members.add(Constants.IP);
                }
            }
            catch (Exception e) {
                log.error("failed to get deployId.", (Throwable)e);
                throw new IllegalStateException("failed to get deployId.", e);
            }
        }
        return members;
    }
}
