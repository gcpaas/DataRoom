import type { RouteRecordRaw } from 'vue-router'

export const appRoutes: RouteRecordRaw[] = [
  {
    path: '/',
    name: 'home',
    redirect: '/dataRoom/page/index',
  },
  {
    path: '/dataRoom/agent',
    name: 'agentHome',
    component: () => import('@/dataRoom/agent-home/index.vue'),
  },
  {
    path: '/login',
    name: 'login',
    component: () => import('@/dataRoom/login/Login.vue'),
  },
  {
    path: '/error',
    name: 'error',
    component: () => import('@/dataRoom/error.vue'),
  },
  {
    path: '/dataRoom',
    name: 'dataRoom',
    component: () => import('@/dataRoom/layout/UpDownLayout.vue'),
    children: [
      {
        path: 'page/index',
        name: 'page',
        component: () => import('@/dataRoom/page/index.vue'),
      },
      {
        path: 'resource/index',
        name: 'resource',
        component: () => import('@/dataRoom/resource/index.vue'),
      },
      {
        path: 'bizComponent/index',
        name: 'bizComponent',
        component: () => import('@/dataRoom/biz-component/index.vue'),
      },
      {
        path: 'dataSource/index',
        name: 'dataSource',
        component: () => import('@/dataRoom/data-source/index.vue'),
      },
      {
        path: 'dataset/index',
        name: 'dataset',
        component: () => import('@/dataRoom/dataset/index.vue'),
      },
      {
        path: 'map/index',
        name: 'map',
        component: () => import('@/dataRoom/map/index.vue'),
      },
      {
        path: 'console',
        name: 'console',
        component: () => import('@/dataRoom/console/ConsoleLayout.vue'),
        redirect: '/dataRoom/console/user',
        children: [
          {
            path: 'user',
            name: 'consoleUser',
            component: () => import('@/dataRoom/user/index.vue'),
          },
          {
            path: 'profile',
            name: 'consoleProfile',
            component: () => import('@/dataRoom/profile/index.vue'),
          },
          {
            path: 'log',
            name: 'consoleAccessLog',
            component: () => import('@/dataRoom/operation-log/index.vue'),
          },
          {
            path: 'ai-generation',
            name: 'consoleAiGeneration',
            component: () => import('@/dataRoom/ai-generation/index.vue'),
          },
          {
            path: 'access-log',
            redirect: '/dataRoom/console/log',
          },
        ],
      },
      {
        path: 'profile',
        redirect: '/dataRoom/console/profile',
      },
      {
        path: 'user',
        redirect: '/dataRoom/console/user',
      },
    ],
  },
  {
    path: '/dataRoom/bizComponentDesigner/:code',
    name: 'bizComponentDesigner',
    component: () => import('@/dataRoom/biz-component/Editor.vue'),
  },
  {
    path: '/dataRoom/visualScreenDesigner/:pageCode',
    name: 'visualScreenDesigner',
    component: () => import('@/dataRoom/visual-screen-designer/VisualScreenDesigner.vue'),
  },
  {
    path: '/dataRoom/visualScreenPreview/:pageStatus/:pageCode',
    name: 'visualScreenPreview',
    component: () => import('@/dataRoom/visual-screen-designer/preview/VisualScreenPreview.vue'),
  },
  {
    path: '/dataRoom/pageDesigner/:pageCode',
    name: 'pageDesigner',
    component: () => import('@/dataRoom/page-designer/PageDesigner.vue'),
  },
  {
    path: '/dataRoom/pagePreviewer/:pageStatus/:pageCode',
    name: 'pagePreviewer',
    component: () => import('@/dataRoom/page-designer/preview/PagePreviewer.vue'),
  },
]
