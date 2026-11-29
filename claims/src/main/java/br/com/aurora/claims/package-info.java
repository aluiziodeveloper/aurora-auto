/** The claims context. It asks the policy and inspection contexts through their application, and nothing else. */
@ApplicationModule(allowedDependencies = {"shared", "policy :: application", "inspection :: application"})
package br.com.aurora.claims;

import org.springframework.modulith.ApplicationModule;
