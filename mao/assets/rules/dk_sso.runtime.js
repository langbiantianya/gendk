(() => {
	const runtime = globalThis.__gendk_rule_runtime;
	if (!runtime) {
		throw new Error('Go 规则运行时未加载');
	}

	const fieldText = runtime.helpers.fieldText;

	function trimTrailingSlash(value) {
		return fieldText(value).replace(/\/+$/, '');
	}

	function coalesce(...values) {
		for (const value of values) {
			const text = fieldText(value);
			if (text.trim() !== '') {
				return text;
			}
		}
		return '';
	}

	function requireEnvironmentFields(environment, index, fields) {
		for (const [key, label] of fields) {
			if (fieldText(environment[key]).trim() === '') {
				throw new Error(`第 ${index + 1} 个 SSO 环境缺少 ${label}`);
			}
		}
	}

	function processEnvironment(environment, index) {
		if (!environment || typeof environment !== 'object' || Array.isArray(environment)) {
			throw new Error(`第 ${index + 1} 个 SSO 环境配置格式无效`);
		}
		const name = fieldText(environment.name).trim();
		if (!/^[A-Za-z0-9][A-Za-z0-9_.-]*$/.test(name)) {
			throw new Error(`第 ${index + 1} 个 SSO 环境名称只能包含字母、数字、下划线、中划线和点`);
		}
		const provider = fieldText(environment.provider).trim();
		const protocol = fieldText(environment.protocol).trim();
		const allowedProtocols = {
			microsoft: ['oidc', 'saml2'],
			okta: ['oidc', 'saml2'],
			google: ['oidc'],
			generic: ['oidc', 'oauth2'],
			wecom: ['oauth2'],
			feishu: ['oauth2'],
			qq: ['oauth2'],
			wechat: ['oauth2']
		};
		if (!allowedProtocols[provider]?.includes(protocol)) {
			throw new Error(`环境 ${name} 的 IdP 提供商或接入方式无效`);
		}
		requireEnvironmentFields(environment, index, [
			['publicBaseURL', 'SSO 服务公网地址'],
			['provider', 'IdP 提供商'],
			['protocol', '接入方式']
		]);
		const requiredByProvider = {
			microsoft: [
				['microsoftTenantID', 'Microsoft Tenant ID'],
				...(protocol === 'oidc'
					? [
							['microsoftClientID', 'Microsoft Client ID'],
							['microsoftClientSecret', 'Microsoft Client Secret']
						]
					: [['samlCertificate', 'SAML 签名证书']])
			],
			okta:
				protocol === 'oidc'
					? [
							['oktaOrgURL', 'Okta 组织地址'],
							['oktaClientID', 'Okta Client ID'],
							['oktaClientSecret', 'Okta Client Secret']
						]
					: [
							['oktaSAMLSSOURL', 'Okta SAML SSO URL'],
							['oktaSAMLIDPEntityID', 'Okta IdP Entity ID'],
							['samlCertificate', 'SAML 签名证书']
						],
			google: [
				['googleClientID', 'Google Client ID'],
				['googleClientSecret', 'Google Client Secret']
			],
			generic: [
				['genericAuthorizationURL', '通用授权地址'],
				['genericTokenURL', '通用 Token 地址'],
				['genericUserInfoURL', '通用 UserInfo 地址'],
				['genericClientID', '通用 Client ID'],
				['genericClientSecret', '通用 Client Secret']
			],
			wecom: [
				['wecomCorpID', '企业微信 Corp ID'],
				['wecomAgentID', '企业微信 Agent ID'],
				['wecomCorpSecret', '企业微信 Corp Secret'],
				['wecomAuthorizationMode', '企业微信授权模式']
			],
			feishu: [
				['feishuAppID', '飞书 App ID'],
				['feishuAppSecret', '飞书 App Secret'],
				['feishuUsernameAttribute', '飞书用户名映射字段']
			],
			qq: [
				['qqAppID', 'QQ App ID'],
				['qqAppKey', 'QQ App Key'],
				['qqUsernameAttribute', 'QQ 用户名映射字段']
			],
			wechat: [
				['wechatAppID', '微信 App ID'],
				['wechatAppSecret', '微信 App Secret'],
				['wechatUsernameAttribute', '微信用户名映射字段']
			]
		};
		requireEnvironmentFields(environment, index, requiredByProvider[provider]);
		if (protocol === 'saml2' && fieldText(environment.samlDecryptEncryptedAssertion) === 'true') {
			requireEnvironmentFields(environment, index, [['samlDecryptionPrivateKey', 'SAML 解密私钥']]);
		}

		const publicBaseURL = fieldText(environment.publicBaseURL).trim();
		const callbackURL = `${trimTrailingSlash(publicBaseURL)}/api/sso/login`;
		const entityID = coalesce(environment.ssoEntityID, callbackURL);
		const audience = coalesce(environment.ssoAudience, entityID);
		const oktaOrgURL = trimTrailingSlash(environment.oktaOrgURL);
		const oktaOIDCBaseURL = coalesce(
			environment.oktaOIDCBaseURL,
			oktaOrgURL ? `${oktaOrgURL}/oauth2/default/v1` : ''
		);
		return {
			Name: name,
			Provider: provider,
			Protocol: protocol,
			SendMetrics: fieldText(environment.sendMetrics) === 'true',
			SSOPublicBaseURL: publicBaseURL,
			SSOCallbackURL: callbackURL,
			SSOEntityID: entityID,
			SSOAudience: audience,
			OktaOrgURL: fieldText(environment.oktaOrgURL),
			OktaOIDCBaseURL: oktaOIDCBaseURL,
			OktaClientID: fieldText(environment.oktaClientID),
			OktaClientSecret: fieldText(environment.oktaClientSecret),
			OktaSAMLSSOURL: fieldText(environment.oktaSAMLSSOURL),
			OktaSAMLIDPEntityID: fieldText(environment.oktaSAMLIDPEntityID),
			MicrosoftTenantID: fieldText(environment.microsoftTenantID),
			MicrosoftClientID: fieldText(environment.microsoftClientID),
			MicrosoftClientSecret: fieldText(environment.microsoftClientSecret),
			MicrosoftSAMLSSOURL: fieldText(environment.microsoftSAMLSSOURL),
			MicrosoftSAMLIDPEntityID: fieldText(environment.microsoftSAMLIDPEntityID),
			GoogleClientID: fieldText(environment.googleClientID),
			GoogleClientSecret: fieldText(environment.googleClientSecret),
			GenericAuthorizationURL: fieldText(environment.genericAuthorizationURL).trim(),
			GenericTokenURL: fieldText(environment.genericTokenURL).trim(),
			GenericUserInfoURL: fieldText(environment.genericUserInfoURL).trim(),
			GenericClientID: fieldText(environment.genericClientID).trim(),
			GenericClientSecret: fieldText(environment.genericClientSecret),
			GenericScope: coalesce(
				environment.genericScope,
				protocol === 'oidc' ? 'openid profile email' : ''
			).trim(),
			GenericSubjectClaim: coalesce(environment.genericSubjectClaim, 'sub').trim(),
			GenericUsernameClaim: coalesce(environment.genericUsernameClaim, 'preferred_username').trim(),
			GenericDisplayNameClaim: coalesce(environment.genericDisplayNameClaim, 'name').trim(),
			GenericEmailClaim: coalesce(environment.genericEmailClaim, 'email').trim(),
			WeComCorpID: fieldText(environment.wecomCorpID),
			WeComAgentID: fieldText(environment.wecomAgentID),
			WeComCorpSecret: fieldText(environment.wecomCorpSecret),
			WeComAuthorizationMode: fieldText(environment.wecomAuthorizationMode),
			FeishuAppID: fieldText(environment.feishuAppID),
			FeishuAppSecret: fieldText(environment.feishuAppSecret),
			FeishuUsernameAttribute: fieldText(environment.feishuUsernameAttribute),
			QQAppID: fieldText(environment.qqAppID),
			QQAppKey: fieldText(environment.qqAppKey),
			QQUsernameAttribute: fieldText(environment.qqUsernameAttribute),
			WeChatAppID: fieldText(environment.wechatAppID),
			WeChatAppSecret: fieldText(environment.wechatAppSecret),
			WeChatUsernameAttribute: fieldText(environment.wechatUsernameAttribute),
			SAMLCertificate: fieldText(environment.samlCertificate),
			SAMLDecryptEncryptedAssertion: fieldText(environment.samlDecryptEncryptedAssertion),
			SAMLDecryptionPrivateKey: fieldText(environment.samlDecryptionPrivateKey)
		};
	}

	function processValues(values) {
		let environments;
		try {
			environments = JSON.parse(fieldText(values.SSOEnvironments));
		} catch {
			throw new Error('SSO 环境配置不是有效的 JSON');
		}
		if (!Array.isArray(environments) || environments.length === 0) {
			throw new Error('至少需要配置一个 SSO 环境');
		}
		const environmentNames = new Set();
		return {
			...values,
			SSOEnvironments: environments.map((environment, index) => {
				const processed = processEnvironment(environment, index);
				const nameKey = processed.Name.toLowerCase();
				if (environmentNames.has(nameKey)) {
					throw new Error(`SSO 环境名称 ${processed.Name} 重复`);
				}
				environmentNames.add(nameKey);
				return processed;
			})
		};
	}

	runtime.registerRuntime('dk_sso', { processValues });
})();
